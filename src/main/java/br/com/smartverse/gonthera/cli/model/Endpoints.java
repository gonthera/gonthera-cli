package br.com.smartverse.gonthera.cli.model;


import lombok.Data;

@Data
public class Endpoints {

    private String comment;
    private String methodName;
    private String httpMethod;
    private String grouper = "";
    private boolean actionResult = false;
    private Metadata metadata;
    private Permissions permissions = new Permissions();

    public boolean usesQueryParameters() {
        return "GET".equals(httpMethod) || "DELETE".equals(httpMethod);
    }
}
