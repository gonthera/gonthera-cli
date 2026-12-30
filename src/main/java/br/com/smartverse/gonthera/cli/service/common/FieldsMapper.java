package br.com.smartverse.gonthera.cli.service.common;



import br.com.smartverse.gonthera.cli.enuns.Language;
import br.com.smartverse.gonthera.cli.model.EntityFields;

import java.util.LinkedHashMap;
import java.util.Map;

import static br.com.smartverse.gonthera.cli.service.common.Common.*;

public class FieldsMapper {

    private static final Map<String,String> JAVA_FIELD_TYPES = setFieldTypesMap(Language.JAVA);
    private static final Map<String,String> DOTNET_FIELD_TYPES = setFieldTypesMap(Language.DOTNET);
    private static final Map<String,String> DEFAULT_FIELD_TYPES = setFieldTypesMap(null);
    private static Map<String,String> typeFieldsDatabase = new LinkedHashMap<>();

    public static String getFieldTypeEntity(String type){
        var typeFields = getFieldTypesMap();
        if(properties.getEnums() != null && properties.getEnums().stream().anyMatch(e -> e.enumName.equalsIgnoreCase(type))){
            return typeFields.getOrDefault(type,firstCharacterUpperCase(type));
        }
        return typeFields.getOrDefault(type,firstCharacterUpperCase(type).concat("Entity"));
    }

    public static String getFieldTypeDto(String type){
        var typeFields = getFieldTypesMap();
        if(properties.getEnums() != null && properties.getEnums().stream().anyMatch(e -> e.enumName.equalsIgnoreCase(type))){
            return typeFields.getOrDefault(type,firstCharacterUpperCase(type));
        }
        return typeFields.getOrDefault(type,firstCharacterUpperCase(type).concat("DTO"));
    }

    private static Map<String,String> getFieldTypesMap(){
        var language = properties.getLanguage();
        if(language == Language.JAVA) return JAVA_FIELD_TYPES;
        if(language == Language.DOTNET) return DOTNET_FIELD_TYPES;
        return DEFAULT_FIELD_TYPES;
    }

    private static Map<String,String> setFieldTypesMap(Language language){
        Map<String,String> typeFields = new LinkedHashMap<>();
        if(language == Language.JAVA){
            typeFields.put("uuid","UUID");
            typeFields.put("string","String");
            typeFields.put("password","String");
            typeFields.put("datetime","LocalDateTime");
            typeFields.put("date","LocalDate");
            typeFields.put("int","Integer");
            typeFields.put("boolean","boolean");
            typeFields.put("byte","byte");
            typeFields.put("byte[]","byte[]");
            typeFields.put("inputStream","InputStream");
            typeFields.put("map","Map<String, Object>");
        }
        else if(language == Language.DOTNET){

            typeFields.put("uuid","Guid?");
            typeFields.put("string","string");
            typeFields.put("password","string");
            typeFields.put("datetime","DateTime");
            typeFields.put("date","DateTime");
            typeFields.put("int","int?");
            typeFields.put("boolean","bool");
        }


        typeFields.put("integer","int");
        typeFields.put("long","Long");
        typeFields.put("decimal","Double");
        typeFields.put("double","Double");

        if(language == Language.DOTNET){
            typeFields.put("long","long");
            typeFields.put("decimal","decimal");
            typeFields.put("double","double");
            typeFields.put("byte","byte");
            typeFields.put("byte[]","byte[]");
            typeFields.put("map","Dictionary<string, object>");
        }
        return typeFields;
    }

    /**
     * Converte o tipo, para o tipo do banco de dados
     * @param type
     * @param fields
     * @return
     */
    public static String getFieldTypeDb(String type, EntityFields fields){
        var output = getFieldTypeDb(type);
        if(fields.getMetadata() != null && fields.getMetadata().isKey()){
            if(output.equals("integer")) return "serial";
            if(output.equals("bigint")) return "bigserial";
        }
        return output;
    }

    static String getFieldTypeDb(String type){
        var output = "";
        if(typeFieldsDatabase.isEmpty()){
            setFieldTypesDbMap();
        }

        var typePk = properties.getEntities().stream().filter(entity -> entity.getEntityName().equals(type)).findFirst().orElse(null);
        if(typePk != null){
            var field = typePk.getEntityFields().stream().filter(item -> item.getMetadata() != null && item.getMetadata().isKey()).findFirst().orElse(null);
            if(field != null){
                output = typeFieldsDatabase.getOrDefault(type,typeFieldsDatabase.getOrDefault(field.getFieldProperties().getFieldType(),""));
            }

        }else {
            if(properties.getEnums() != null && properties.getEnums().stream().anyMatch(e -> e.enumName.equalsIgnoreCase(type))){
                output = typeFieldsDatabase.getOrDefault(type,"int");
            } else {
                output = typeFieldsDatabase.getOrDefault(type,"uuid");
            }

        }

        return output;
    }

    private static void setFieldTypesDbMap(){

        typeFieldsDatabase.put("uuid","uuid");
        typeFieldsDatabase.put("boolean","boolean");
        typeFieldsDatabase.put("password","varchar");
        typeFieldsDatabase.put("string","varchar");
        typeFieldsDatabase.put("datetime","timestamp");
        typeFieldsDatabase.put("date","date");
        typeFieldsDatabase.put("int","integer");
        typeFieldsDatabase.put("integer","integer");
        typeFieldsDatabase.put("long","bigint");
        typeFieldsDatabase.put("decimal","numeric");
        typeFieldsDatabase.put("double","numeric");
        typeFieldsDatabase.put("byte[]","bytea");
        typeFieldsDatabase.put("map","jsonb");
    }


}
