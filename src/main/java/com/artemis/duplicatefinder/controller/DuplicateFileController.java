package com.artemis.duplicatefinder.controller;

import com.artemis.duplicatefinder.dto.DuplicateScanRequest;
import com.artemis.duplicatefinder.service.DuplicateFileService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Controller REST responsável por expor a API de busca de arquivos duplicados.
 *
 * Essa classe recebe a requisição HTTP, repassa os dados para o serviço
 * responsável pela regra de negócio e retorna o resultado ao cliente.
 */
@RestController
@RequestMapping("/api/files")
public class DuplicateFileController {

    private final DuplicateFileService duplicateFileService;

    public DuplicateFileController(DuplicateFileService duplicateFileService) {
        this.duplicateFileService = duplicateFileService;
    }

    /**
     * Endpoint responsável por iniciar a varredura de arquivos duplicados.
     *
     * Exemplo de chamada:
     *
     * POST /api/files/duplicates
     *
     * @param request objeto contendo o diretório de origem e o diretório de destino
     * @return mapa com os grupos de arquivos duplicados encontrados
     * @throws Exception caso ocorra erro durante o processamento
     */
    @PostMapping("/duplicates")
    public ResponseEntity<Map<String, List<String>>> scanDuplicates(@RequestBody DuplicateScanRequest request) throws Exception {
        Map<String, List<String>> result = duplicateFileService.findAndCopyDuplicates(
                request.getSourceDirectory(),
                request.getDuplicateDirectory()
        );
        return ResponseEntity.ok(result);
    }
}
