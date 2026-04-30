package com.artemis.duplicatefinder.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * DTO responsável por receber os dados da requisição.
 *
 * Essa classe representa o corpo JSON enviado pelo usuário,
 * contendo o diretório que será analisado e o diretório onde
 * os arquivos duplicados serão copiados.
 */
@Data
public class DuplicateScanRequest {
    @NotBlank
    private String sourceDirectory;
    @NotBlank
    private String duplicateDirectory;
}
