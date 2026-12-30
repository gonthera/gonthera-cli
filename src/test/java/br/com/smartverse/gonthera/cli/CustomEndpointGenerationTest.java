package br.com.smartverse.gonthera.cli;

import br.com.smartverse.gonthera.cli.enuns.Language;
import br.com.smartverse.gonthera.cli.model.Properties;
import br.com.smartverse.gonthera.cli.service.GenerateSource;
import br.com.smartverse.gonthera.cli.service.common.Common;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CustomEndpointGenerationTest {
    @Rule
    public TemporaryFolder output = new TemporaryFolder();

    @Test
    public void generatesSpringMappingsAndBindings() throws Exception {
        Path endpoints = generate(Language.JAVA, "com.example.api")
                .resolve("target/generated-sources/gonthera/com/example/api/endpoints");

        assertContains(endpoints.resolve("ReplaceItem.java"), "@PutMapping(\"replaceItem\")",
                "replaceItem(@RequestBody ReplaceItemInput input)");
        assertContains(endpoints.resolve("RemoveItem.java"), "@DeleteMapping(\"removeItem\")",
                "@RequestParam(value=\"itemId\",required=false) int itemId");
        assertContains(endpoints.resolve("ResetItems.java"), "@PutMapping(\"resetItems\")", "resetItems()");
        assertContains(endpoints.resolve("FindItem.java"), "@GetMapping(\"findItem\")", "@RequestParam");
        assertContains(endpoints.resolve("CreateItem.java"), "@PostMapping(\"createItem\")", "@RequestBody CreateItemInput");
    }

    @Test
    public void generatesAspNetVerbsAndBindings() throws Exception {
        Path endpoints = generate(Language.DOTNET, "ExampleBackend").resolve("ExampleBackend.Api/Generated/Endpoints");

        assertContains(endpoints.resolve("ItemsPrimitive.cs"), "[AcceptVerbs(\"PUT\")]", "[Route(\"replaceItem\")]",
                "ReplaceItemOutput ReplaceItem([FromBody] ReplaceItemInput input)",
                "[AcceptVerbs(\"DELETE\")]", "[Route(\"removeItem\")]", "IActionResult RemoveItem([FromQuery] int itemId)");
        assertContains(endpoints.resolve("ResetItemsPrimitive.cs"), "[AcceptVerbs(\"PUT\")]", "IActionResult ResetItems()");
        assertContains(endpoints.resolve("FindItemPrimitive.cs"), "[AcceptVerbs(\"GET\")]", "[FromQuery] int itemId");
        assertContains(endpoints.resolve("CreateItemPrimitive.cs"), "[AcceptVerbs(\"POST\")]", "[FromBody] CreateItemInput input");
    }

    @Test
    public void generatesOptInAspNetResultsAndNullableOutputTypes() throws Exception {
        Path root = generate(Language.DOTNET, "ExampleBackend", "["
                + "{\"methodName\":\"readClub\",\"httpMethod\":\"GET\",\"actionResult\":true,\"metadata\":{\"input\":[],\"output\":["
                + "{\"parameterName\":\"Id\",\"parameterType\":\"long\",\"nullable\":true},"
                + "{\"parameterName\":\"ExternalId\",\"parameterType\":\"uuid\",\"nullable\":true},"
                + "{\"parameterName\":\"Price\",\"parameterType\":\"decimal\"},"
                + "{\"parameterName\":\"Score\",\"parameterType\":\"double\"},"
                + "{\"parameterName\":\"Flag\",\"parameterType\":\"byte\"},"
                + "{\"parameterName\":\"Data\",\"parameterType\":\"byte[]\"},"
                + "{\"parameterName\":\"Info\",\"parameterType\":\"map\"},"
                + "{\"parameterName\":\"Labels\",\"parameterType\":\"map\",\"valueType\":\"string\",\"list\":true,\"nullable\":true}]}},"
                + "{\"methodName\":\"resetClub\",\"httpMethod\":\"POST\",\"actionResult\":true,\"metadata\":{\"input\":[]}},"
                + "{\"methodName\":\"listClubs\",\"httpMethod\":\"GET\",\"actionResult\":true,\"metadata\":{\"input\":[],"
                + "\"output\":[{\"parameterName\":\"Result\",\"parameterType\":\"ResponseData\"}]}}]");
        Path primitives = root.resolve("ExampleBackend.Api/Generated/Endpoints");
        assertContains(primitives.resolve("ReadClubPrimitive.cs"), "Task<ActionResult<ReadClubOutput>> ReadClub()");
        assertContains(primitives.resolve("ResetClubPrimitive.cs"), "Task<IActionResult> ResetClub()");
        assertContains(primitives.resolve("ListClubsPrimitive.cs"), "Task<ActionResult<ResponseData>> ListClubs()");
        assertContains(root.resolve("ExampleBackend.Application/Generated/Endpoints/ReadClubOutput.cs"),
                "long? Id", "Guid? ExternalId", "decimal Price", "double Score", "byte Flag", "byte[] Data",
                "Dictionary<string, object> Info", "List<Dictionary<string, string>>? Labels");
    }

    @Test
    public void generatesExpressRoutesAndMatchingOpenApi() throws Exception {
        Path generated = generate(Language.NODE, "example-backend").resolve("src/generated");

        assertContains(generated.resolve("endpoints/replaceItem.endpoint.ts"),
                "router.put('/replaceItem'", "(request.body ?? {}) as unknown as ReplaceItemInput");
        assertContains(generated.resolve("endpoints/removeItem.endpoint.ts"),
                "router.delete('/removeItem'", "request.query as unknown as RemoveItemInput");
        assertContains(generated.resolve("endpoints/findItem.endpoint.ts"), "router.get('/findItem'", "request.query");
        assertContains(generated.resolve("endpoints/createItem.endpoint.ts"), "router.post('/createItem'", "request.body");

        String openApi = Files.readString(generated.resolve("documentation/openapi.ts"));
        JsonObject paths = JsonParser.parseString(openApi.substring(openApi.indexOf('{'), openApi.lastIndexOf('}') + 1))
                .getAsJsonObject().getAsJsonObject("paths");
        JsonObject put = paths.getAsJsonObject("/replaceItem").getAsJsonObject("put");
        assertTrue(put.has("requestBody"));
        assertFalse(put.has("parameters"));
        JsonObject delete = paths.getAsJsonObject("/removeItem").getAsJsonObject("delete");
        assertFalse(delete.has("requestBody"));
        JsonObject parameter = delete.getAsJsonArray("parameters").get(0).getAsJsonObject();
        assertEquals("itemId", parameter.get("name").getAsString());
        assertEquals("query", parameter.get("in").getAsString());
        assertFalse(paths.getAsJsonObject("/resetItems").getAsJsonObject("put").has("requestBody"));
    }

    private Path generate(Language language, String mainPackage) throws Exception {
        return generate(language, mainPackage, Files.readString(Path.of("src/test/resources/custom-endpoints/endpoints.json")));
    }

    private Path generate(Language language, String mainPackage, String endpoints) throws Exception {
        Path root = output.getRoot().toPath();
        Path configuration = Files.createDirectory(root.resolve(".gonthera"));
        Files.writeString(configuration.resolve("project.json"), String.format(
                "{\"mainPackage\":\"%s\",\"projectName\":\"custom-endpoints\",\"language\":\"%s\",\"entities\":[],\"enums\":[]}",
                mainPackage, language));
        Files.writeString(configuration.resolve("endpoints.json"), endpoints);
        String previousDirectory = System.getProperty("user.dir");
        Properties previousProperties = Common.properties;
        Path previousResourcePath = Common.resourcePath;
        try {
            System.setProperty("user.dir", root.toString());
            new GenerateSource().generateSource();
        } finally {
            System.setProperty("user.dir", previousDirectory);
            Common.properties = previousProperties;
            Common.resourcePath = previousResourcePath;
        }
        return root;
    }

    private void assertContains(Path file, String... fragments) throws Exception {
        String content = Files.readString(file);
        for (String fragment : fragments) {
            assertTrue(file + " should contain " + fragment + "\n" + content, content.contains(fragment));
        }
    }
}
