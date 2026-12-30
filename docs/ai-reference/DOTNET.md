# Gonthera CLI 2.2.4 — Referência técnica para IA — .NET 10

## Finalidade e status

Esta referência cobre o alvo `DOTNET` para serviços ASP.NET Core com EF Core 10 e
PostgreSQL. A saída é uma solução em quatro projetos, não o layout legado `_gen`.
Use [o guia de geração .NET](../DOTNET.md) para migrar projetos existentes.

Em caso de divergência, confira `GenerateDotNet`, `DotNetProjectLayout`, os templates
em `src/main/resources/xsd/dotnet` e os testes de geração. Os contratos JSON são
validados pelos modelos e validadores compartilhados.

## Invariantes

- Nunca edite arquivos em `Generated` ou em `target/gonthera-dotnet-staging`.
- Preserve `Program.cs`, arquivos de projeto, classes concretas e arquivos `.Custom.cs`.
  O gerador só cria esses arquivos quando não existem.
- Use os namespaces das camadas, sem o segmento `Generated`.
- Não reintroduza dependências de `DataOnBackend`, `DBMigrator` ou de um contexto externo.
- Autenticação, migrations, configuração de produção e regras de negócio pertencem ao consumidor.

## Execução

Pré-requisitos: Java 11+ para o JAR, SDK .NET 10 para a solução gerada e PostgreSQL
para executar operações de persistência. Na raiz do serviço, com os contratos
abaixo em `.gonthera` e o JAR da 2.2.4 disponível:

```bash
java -jar gonthera-cli-2.2.4.jar --validate
java -jar gonthera-cli-2.2.4.jar
dotnet build CustomerBackend.slnx
dotnet run --project CustomerBackend.Api -- --urls http://localhost:5080
```

`--validate` não gera nem apaga fontes. Para testar o CRUD, configure
`ConnectionStrings__Default` no ambiente ou `ConnectionStrings:Default` na
configuração do projeto Api. O bootstrap usa Npgsql, registra os controllers e
mapeia as rotas; não cria nem migra as tabelas automaticamente.

## Configuração modular

```text
.gonthera/
├── project.json
├── entities.json
├── endpoints.json
├── enums.json
└── messaging.json
```

`.gonthera/project.json`:

```json
{
  "mainPackage": "CustomerBackend",
  "projectName": "customer-service",
  "language": "DOTNET"
}
```

Os arquivos de coleções contêm arrays diretamente. Arquivos separados sobrescrevem
apenas suas seções. Não adicione `database`: o validador rejeita esse objeto quando
a linguagem não é Node. `authorization.json` configura classes exclusivas do Java.
Evite que `mainPackage` coincida com um tipo gerado: para a entidade `customer`,
`mainPackage: "CustomerService"` colide com a classe `CustomerService` no registro de DI.

No formato único:

```json
{
  "mainPackage": "CustomerBackend",
  "projectName": "customer-service",
  "language": "DOTNET",
  "entities": [],
  "endpoints": [],
  "enums": []
}
```

## Contrato de entidade

Exemplo para `.gonthera/entities.json`:

```json
[
  {
    "entityName": "customer",
    "tableName": "customer",
    "generateDefaultControllers": true,
    "entityFields": [
      {
        "fieldName": "id",
        "fieldProperties": { "fieldType": "uuid" },
        "metadata": { "nullable": false, "key": true }
      },
      {
        "fieldName": "name",
        "fieldProperties": { "fieldType": "string" },
        "metadata": { "nullable": false, "key": false }
      }
    ]
  }
]
```

Semântica relevante:

- `entityName`: base da Entity, DTO, Repository, Service e Controller.
- `tableName`: nome da tabela, derivado de `entityName` se omitido. A rota do CRUD usa `entityName`.
- Declare exatamente um campo com `metadata.key: true`. Para persistência, use
  `fieldName: "id"` nas PKs: o repository gerado consulta a propriedade `Id`.
- `generateDefaultControllers: false` desativa o controller, não o restante da persistência.
- `controllerAbstract: true` deixa também o scaffold abstrato. Crie um controller
  concreto manual para expor as rotas. O padrão é `false`.
- `serviceAbstract` é exclusivo do Java. No .NET, o gerador cria a base abstrata
  e o service concreto customizável independentemente dessa opção.
- `onlyDTO: true` gera o DTO, sem entidade persistida, repository, service ou controller.
- `classExtends`: não é aplicado de forma confiável.

Aliases `generateDefaultHandlers` e `handlerAbstract` são aceitos com warning; nomes
novos prevalecem. O par antigo `Handler/HandlerImpl` não é mais gerado.

## Campos e tipos

| `fieldType` | Tipo C# observado | PostgreSQL |
| --- | --- | --- |
| `uuid` | `Guid?` | `uuid` |
| `string`, `password` | `string` | `varchar` |
| `datetime`, `date` | `DateTime` | `timestamp` / `date` |
| `int` | `int?` | `integer`, PK pode virar `serial` |
| `integer` | `int` | `integer`, PK pode virar `serial` |
| `long` | `long` | `bigint`, PK usa `bigserial` |
| `decimal` | `decimal` | `numeric` |
| `double` | `double` | `numeric` |
| `boolean` | `bool` | `boolean` |
| `byte` | `byte` | |
| `byte[]` | `byte[]` | `bytea` |
| `map` | `Dictionary<string, object>` | `jsonb` |

Uma referência a entidade gera o tipo Entity ou DTO correspondente. O mapper
reconhece enums ignorando a diferença entre maiúsculas e minúsculas.
Na persistência de dicionários, confira também a configuração de mapeamento JSON
do EF Core/Npgsql no projeto consumidor.

## Pipeline e arquivos gerados

`GenerateDotNet` renderiza os templates em `target/gonthera-dotnet-staging`.
`DotNetProjectLayout` organiza o resultado a partir de `mainPackage`:

| Projeto | Em `Generated` | Pontos de extensão manuais |
| --- | --- | --- |
| `CustomerBackend.Domain` | Entidades e enums | Partials de entidades |
| `CustomerBackend.Application` | DTOs, converters, contratos de repository, bases de service e DTOs de endpoints | Partials de DTOs e services concretos |
| `CustomerBackend.Infrastructure` | Bases de repository, `CustomDbContext`, DI e RabbitMQ opcional | Repositories concretos, `ApiDbContext` e implementação de mensageria |
| `CustomerBackend.Api` | Bases dos controllers CRUD e primitives de endpoints customizados | `Program.cs`, controllers concretos e implementações dos primitives |

Cada projeto tem seu próprio `.csproj` e a raiz recebe `CustomerBackend.slnx`.
`static/` contém `postgree.sql`, `properties.json` e `resources.json`; não é publicado
automaticamente como conteúdo HTTP.

## Arquitetura CRUD e DI

`CustomerController` → `CustomerService` → `ICustomerRepository` →
`CustomerRepository` → `ApiDbContext`. O service usa o converter para transformar
DTOs em entities e vice-versa. A listagem retorna `ResponseData` do repository.

| Método e rota | Operação do scaffold |
| --- | --- |
| `GET /customer` | Listagem com `RequestData` na query string |
| `GET /customer/{id}` | Consulta por ID |
| `POST /customer` | Criação com DTO JSON |
| `PUT /customer/{id}` | Atualização com DTO JSON; o repository padrão atualiza a partir do objeto convertido, então mantenha também o ID no DTO |
| `DELETE /customer/{id}` | Exclusão, com resposta `200` e campos `message` e `id` |
| `POST /customer/import` | Itera a lista de DTOs e chama o service; não implica transação atômica do lote |

`AddGeneratedInfrastructure()` registra repositories concretos por interface e
services concretos por tipo. Sobrescreva os métodos `virtual` nas classes manuais
para validação e regras de negócio. O scaffold não define um tratamento uniforme
para registros inexistentes. Valide e trate esses casos na aplicação.

## Paginação e ResponseData

`RequestData` possui defaults:

```csharp
size = 10;
offset = 1;
filter = "";
order = "";
displayFields = "";
```

No repository atual:

- offset não positivo vira 1;
- `Skip((offset - 1) * size)` usa paginação one-based;
- `total` é número de registros filtrados;
- `offset` devolvido continua one-based;
- `size` da resposta recebe `totalPages`, não o tamanho solicitado.

Esse contrato difere de Java/Node e pode ser um defeito histórico. Não “corrija” em
documentação fingindo paridade; qualquer mudança exige decisão de compatibilidade.
Os campos `order` e `displayFields` existem em `RequestData`, mas o repository atual
não os aplica de forma efetiva: ordena fixamente por `Id` e `FindById` ignora
`displayFields`.

## DynamicFilter .NET

O dialeto implementa apenas `eq` e escolhe a primeira espécie de operador lógico
encontrada (`and` ou `or`). Não existe parser equivalente ao Java/Node.

Semântica:

- string: `ToLower().Contains(value.ToLower())`;
- Guid válido: igualdade;
- enum/outros: conversão/`Enum.Parse` e igualdade;
- relação escalar: caminho pontuado, seguindo propriedades C#;
- coleção: marcador `*`, por exemplo `children*.Description eq matriz`;
- coleção usa `Enumerable.Any`.

Limitações:

- sem `isNull`, `notNull`, ranges de data, `ne`, `in` ou parênteses;
- não há precedência lógica robusta;
- apenas uma família lógica por expressão;
- nomes devem corresponder à forma das propriedades C# geradas;
- null em string/caminho pode causar falhas;
- conversões numéricas/nullable e enums são frágeis;
- expressão sem condição válida pode acessar lista vazia.

O frontend deve selecionar o dialeto pela linguagem; filtros Java/Node não são
portáveis por garantia.

## Relacionamentos EF Core

O contrato JSON continua compartilhado:

```json
"relationShips": {
  "fetchType": "LAZY",
  "relationShip": "ManyToOne",
  "mappedBy": "",
  "bidirectional": false,
  "reference": true
}
```

- `bidirectional: false`: proprietário/FK.
- `bidirectional: true`: inverso; `mappedBy` aponta ao campo proprietário.
- `list: true`: coleções OneToMany/ManyToMany.
- Relações podem gerar tipos Entity e DTO e conversão correspondente.

Java/C# possuem geração de relações mais antiga e permissiva que a validação
específica do Node. Sempre gere e compile fixtures com OneToOne, OneToMany,
ManyToOne, ManyToMany e autorrelações antes de aceitar mudanças.

O bootstrap não habilita `UseLazyLoadingProxies()`. Projete o carregamento de
navegações e teste o modelo EF e as consultas; não suponha que `fetchType` do JSON
habilite lazy loading. Use DTOs em vez de retornar entidades diretamente.

## DTOConverter

O service gerado usa métodos estáticos `ToEntity` e `ToDTO`. Para uma conversão
específica, implemente-a no código manual da Application e use-a na sobrescrita
do service. Avalie nulabilidade, coleções e ciclos em relações.

## Endpoints customizados

Defina os contratos em `.gonthera/endpoints.json`. O nome em `methodName` define a
rota na raiz da API. `grouper` agrupa as assinaturas numa classe `*Primitive`;
não adiciona prefixo à URL. Use `""` para gerar uma classe por endpoint.

| `httpMethod` | Origem de `metadata.input` |
| --- | --- |
| `GET`, `DELETE` | Query string, com `[FromQuery]` |
| `POST`, `PUT` | JSON no corpo, com `[FromBody]` e DTO de entrada |

`metadata.input` e `metadata.output` são arrays, inclusive quando vazios. Sem
entrada, a assinatura não recebe argumento. O retorno depende de `actionResult`,
uma propriedade booleana do endpoint. A implementação do controller escolhe o
status HTTP.

| `actionResult` | Com saída | Sem saída |
| --- | --- | --- |
| Omitido ou `false` | `XxxOutput` ou `ResponseData` | `IActionResult` |
| `true` | `Task<ActionResult<XxxOutput>>` ou `Task<ActionResult<ResponseData>>` | `Task<IActionResult>` |

Nos DTOs de entrada e saída, declare `nullable: true` no parâmetro para gerar
`?`. Se `list: true` estiver presente, a anotação é aplicada à lista. Em
parâmetros `map`, `valueType` declara o tipo dos valores. Quando omitido,
o valor é `object`.

```json
[
  {
    "methodName": "normalizeCustomerName",
    "httpMethod": "PUT",
    "grouper": "customerActions",
    "metadata": {
      "input": [{ "parameterName": "name", "parameterType": "string" }],
      "output": [{ "parameterName": "name", "parameterType": "string" }]
    }
  },
  {
    "methodName": "removeCustomerDraft",
    "httpMethod": "DELETE",
    "grouper": "customerActions",
    "metadata": {
      "input": [{ "parameterName": "draftId", "parameterType": "integer" }],
      "output": []
    }
  }
]
```

O gerador cria `CustomerActionsPrimitive` na Api e os DTOs na Application.
Implemente os métodos em `CustomerBackend.Api/Controllers/CustomerActionsController.cs`,
fora de `Generated`:

```csharp
using CustomerBackend.Api.Endpoints;
using CustomerBackend.Application.Endpoints;
using Microsoft.AspNetCore.Mvc;

namespace CustomerBackend.Api.Controllers;

public sealed class CustomerActionsController : CustomerActionsPrimitive
{
    public override NormalizeCustomerNameOutput NormalizeCustomerName(NormalizeCustomerNameInput input)
        => new() { name = input.name.Trim() };

    public override IActionResult RemoveCustomerDraft(int draftId)
        => draftId > 0 ? NoContent() : BadRequest();
}
```

O exemplo só demonstra binding e resposta; não persiste nem exclui dados.
Com a API rodando na porta `5080`, teste:

```bash
curl -i -X PUT http://localhost:5080/normalizeCustomerName \
  -H 'Content-Type: application/json' -d '{"name":"  Ana  "}'
curl -i -X DELETE 'http://localhost:5080/removeCustomerDraft?draftId=42'
```

### Retorno assíncrono por endpoint

Inclua o objeto abaixo no array de `endpoints.json`.

```json
{
  "methodName": "readClubStructure",
  "httpMethod": "GET",
  "actionResult": true,
  "metadata": {
    "input": [{ "parameterName": "clubId", "parameterType": "long" }],
    "output": [
      { "parameterName": "Id", "parameterType": "long" },
      { "parameterName": "Capacity", "parameterType": "long", "nullable": true },
      { "parameterName": "Labels", "parameterType": "map", "valueType": "string" }
    ]
  }
}
```

O controller pode retornar o DTO ou um resultado como `NotFound()`,
`Forbid()` ou `Conflict()`. Neste exemplo, a consulta é simulada.

```csharp
using CustomerBackend.Api.Endpoints;
using CustomerBackend.Application.Endpoints;
using Microsoft.AspNetCore.Mvc;

namespace CustomerBackend.Api.Controllers;

public sealed class ClubStructureController : ReadClubStructurePrimitive
{
    public override Task<ActionResult<ReadClubStructureOutput>> ReadClubStructure(long clubId)
    {
        ActionResult<ReadClubStructureOutput> result = clubId == 42
            ? new ReadClubStructureOutput
            {
                Id = clubId,
                Capacity = null,
                Labels = new() { ["section"] = "principal" }
            }
            : NotFound();
        return Task.FromResult(result);
    }
}
```

`metadata.anonymous: true` emite `[AllowAnonymous]`. Configure autenticação,
autorização e políticas no consumidor; o gerador não aplica as permissões do
JSON por conta própria.

## Banco, SQL e schema

`database.provider` não é aceito no alvo .NET: o scaffold configura PostgreSQL
com EF Core/Npgsql. Use migrations revisadas do serviço ou confira a adequação de
`static/postgree.sql` antes de aplicá-lo. O arquivo é DDL completo, não migration
incremental. Desde a 2.2.3, as FKs de tabelas de junção usam os tipos base das PKs
referenciadas, sem auto incremento; confira no EF o nome e o tipo das colunas.

O `ApiDbContext` recebe opções por DI. A base usa o schema `public` por padrão e
expõe um gancho partial para configuração de modelo. Isso não configura
multitenancy: resolução do tenant, isolamento, seleção de schema e cache de modelo
por tenant são decisões do consumidor.

## RabbitMQ

Quando `messaging.RabbitMq` contém canais `pub` ou `sub`, o gerador cria
configuração, publishers e/ou bases de subscribers em Infrastructure e adiciona
o cliente RabbitMQ 6.8.1 ao projeto novo. Configure uma subclasse de `RabbitConfig`
com `[RabbitExchange("customer.events")]`, implemente subscribers concretos e
registre configuração, publishers e serviços hospedados no bootstrap manual.
Para os publishers gerados, o helper é
`AddRabbitMessaging.AddRabbitMessagingGenerate(builder.Services)`. Credenciais,
bindings e comportamento de consumo devem ser configurados e testados no serviço.

## Checklist de validação

1. Rode `--validate`, regenere e compile a solução com o SDK .NET 10.
2. Regenere de novo e confirme que as classes manuais, o `Program.cs` e os
   `.csproj` foram preservados.
3. Teste o CRUD e o modelo EF no PostgreSQL, incluindo chaves, nulabilidade,
   filtros, paginação e os relacionamentos usados pelo serviço.
4. Para endpoints customizados, teste as rotas e os verbos reais: JSON no
   `PUT`, query no `DELETE` e status definidos na implementação.
5. Confirme que a DI resolve as implementações concretas e que a autenticação e
   a mensageria, se usadas, estão configuradas pelo consumidor.

O serviço irmão `dotnet-test-service` tem um teste de regeneração e uma suíte HTTP
com SQLite temporário. Execute na raiz desse serviço, apontando para o JAR desejado:

```bash
GONTHERA_JAR=../gonthera-cli/docs/downloads/2.2.4/gonthera-cli-2.2.4.jar python3 test.py
```

Esse teste exercita a composição do serviço e o CRUD, mas não valida o DDL
PostgreSQL, isolamento por tenant nem o transporte RabbitMQ.
