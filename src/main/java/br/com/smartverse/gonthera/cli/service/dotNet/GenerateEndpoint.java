package br.com.smartverse.gonthera.cli.service.dotNet;

import br.com.smartverse.gonthera.cli.model.Endpoints;
import br.com.smartverse.gonthera.cli.model.Parameters;
import br.com.smartverse.gonthera.cli.service.common.FieldsMapper;
import br.com.smartverse.gonthera.cli.service.common.GenerateCommon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static br.com.smartverse.gonthera.cli.service.common.Common.*;
import static br.com.smartverse.gonthera.cli.service.common.Validators.validRequestOrResponseData;

public class GenerateEndpoint {

    protected static void generateEndpoint(List<Endpoints> endpoints, String packageName, Path packagePath){
        String mod = loadWxsd("endpoint");
        String primitive = loadWxsd("primitive");


        // Gera as classes de input e output
        endpoints.forEach(endpoint -> {
            try {
                generateInputOutput(endpoint.getMetadata().getInput(),endpoint.getMethodName(),packagePath, packageName, "Input");
                generateInputOutput(endpoint.getMetadata().getOutput(),endpoint.getMethodName(),packagePath, packageName,"Output");
            } catch (IOException ex) {
                ex.printStackTrace();
            }

        });

        var group = endpoints.stream().collect(Collectors.groupingBy(Endpoints::getGrouper));

        // isola as classes que não possui agrupamento
        var isolatedEndpoints = group.entrySet().stream().filter(e -> e.getKey().equals("")).findFirst().orElse(null);
        var groupEndpoints = group.entrySet().stream().filter(e -> !e.getKey().equals("")).collect(Collectors.toList());


        if(isolatedEndpoints != null){
            isolatedEndpoints.getValue().forEach(item -> {
                try{
                    String fileName = stringFormaterJava(item.getMethodName().concat("Primitive"),"", packagePath.toString());
                    var path = Path.of(fileName);
                    var primitives = configureMethods(item,item.getMethodName(), primitive);
                    var entity = configureFileEntity(mod,packageName,primitives);
                    entity = entity.replace("<<className>>",firstCharacterUpperCase(item.getMethodName()).concat("Primitive"));
                    Files.write(path, entity.getBytes(), StandardOpenOption.CREATE);
                }catch (IOException ex){
                    ex.printStackTrace();
                }
            });
        }

        if(groupEndpoints != null){
            groupEndpoints.forEach(item -> {
                try{
                    String fileName = stringFormaterJava(firstCharacterUpperCase(item.getKey()).concat("Primitive"),"", packagePath.toString());
                    var path = Path.of(fileName);
                    AtomicReference<String> primitives = new AtomicReference<>("");
                    item.getValue().forEach(value -> {
                        primitives.set(primitives.get().concat("\n").concat(configureMethods(value,value.getMethodName(), primitive)));
                    });

                    var entity = configureFileEntity(mod,packageName, primitives.get());
                    entity = entity.replace("<<className>>",firstCharacterUpperCase(item.getKey()).concat("Primitive"));
                    Files.write(path, entity.getBytes(), StandardOpenOption.CREATE);
                }catch (IOException ex){
                    ex.printStackTrace();
                }

            });
        }


    }

    private static void generateInputOutput(List<Parameters> parameters, String className, Path packagePath, String packageName, String type) throws IOException {
        System.out.println("iniciado o input");

        if(validRequestOrResponseData(parameters)){
            return;
        }
        var strFields = loadFields(parameters);
        if(strFields.isEmpty()){
            return;
        }
        strFields = loadModel(type,packageName,className, strFields);

        String fileName = stringFormaterJava(className,type, packagePath.toString());
        var path = Path.of(fileName);
        Files.write(path, strFields.getBytes(), StandardOpenOption.CREATE);

    }

    private static String loadFields(List<Parameters> parameters) {
        AtomicReference<String> fields = new AtomicReference<>("");
        parameters.forEach(item -> {
            String tempField = fields.get();
            String fieldType = getParameterType(item);
            if(item.isNullable() && !fieldType.endsWith("?")){
                tempField += String.format("\n#nullable enable annotations\n        public %s? %s { get; set; }\n#nullable restore annotations",
                        fieldType,item.getParameterName());
            } else {
                tempField += String.format("\n        public %s %s { get; set; }",fieldType,item.getParameterName());
            }
            fields.set(tempField);

        });

        return fields.get();
    }

    private static String getParameterType(Parameters parameter){
        String type = FieldsMapper.getFieldTypeDto(parameter.getParameterType());
        String valueType = parameter.getValueType();
        if("map".equals(parameter.getParameterType()) && valueType != null && !valueType.isBlank()){
            String mappedValueType = "object".equals(valueType) ? valueType : FieldsMapper.getFieldTypeDto(valueType);
            type = String.format("Dictionary<string, %s>",mappedValueType);
        }
        return parameter.isList() ? String.format("List<%s>",type) : type;
    }

    private static String loadModel(String type, String packageName,String className, String fields ) {

        String mod = loadWxsd("dtorequest");

        return mod.replace("<<nameSpaceName>>",packageName.concat("_Gen"))
                .replace("<<projetcName>>",packageName)
                .replace("<<entityName>>",firstCharacterUpperCase(className))
                .replace("<<entityFields>>",fields)
                .replace("<<operation>>",type);

    }

    private static String configureFileEntity(String mod,String packageName, String primitives){
        return GenerateCommon.configureFileEntity(mod, packageName,null,"","").replace("<<primitives>>",primitives);
    }

    private static String configureMethods(Endpoints endpoints, String fileName, String primitive){
        var anonymous = "";
        if(endpoints.getMetadata().isAnonymous()){
            anonymous = "[AllowAnonymous]";
        }
        return primitive
                .replace("<<isAnonimous>>",anonymous)
                .replace("<<routeName>>",firstCharacterLowerCase(fileName))
                .replace("<<methodName>>",firstCharacterUpperCase(fileName))
                .replace("<<input>>",setParameterInput(endpoints,fileName))
                .replace("<<output>>",setParameterOutput(endpoints,fileName))
                .replace("<<httpMethod>>",firstCharacterUpperCase(endpoints.getHttpMethod().toUpperCase()));
    }

    private static String setParameterInput(Endpoints endpoints, String fileName){
        var input = endpoints.getMetadata().getInput();
        if(input.isEmpty()){
            return "";
        }
        if(validRequestOrResponseData(input)){
            return endpoints.usesQueryParameters() ? "[FromQuery] RequestData input" : "[FromBody] RequestData input";
        }
        if(!endpoints.usesQueryParameters()){
            return "[FromBody] " + firstCharacterUpperCase(fileName) + "Input input";
        }
        return input.stream()
                .map(parameter -> "[FromQuery] " + getParameterType(parameter) + " " + parameter.getParameterName())
                .collect(Collectors.joining(", "));
    }

    private static String setParameterOutput(Endpoints endpoints, String fileName){
        if(endpoints.getMetadata().getOutput().isEmpty()){
            return endpoints.isActionResult() ? "System.Threading.Tasks.Task<IActionResult>" : "IActionResult";
        }
        var type = validRequestOrResponseData(endpoints.getMetadata().getInput())
                || validRequestOrResponseData(endpoints.getMetadata().getOutput())
                ? "ResponseData" : firstCharacterUpperCase(fileName) + "Output";
        return endpoints.isActionResult() ? "System.Threading.Tasks.Task<ActionResult<" + type + ">>" : type;
    }
}
