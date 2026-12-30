package br.com.smartverse.gonthera.cli.model;

import lombok.Data;

@Data
public class Parameters {

    private String parameterName;
    private String parameterType;
    private String valueType;
    private boolean list = false;
    private boolean nullable = false;
}
