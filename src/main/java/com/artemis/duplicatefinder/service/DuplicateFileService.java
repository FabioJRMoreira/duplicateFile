package com.artemis.duplicatefinder.service;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;

/**
 * Serviço responsável por localizar arquivos duplicados em um diretório.
 *
 * A identificação é feita usando SHA-256, ou seja, pelo conteúdo real
 * do arquivo, e não apenas pelo nome.
 *
 * Diretórios ocultos ou protegidos, como .Trashes, .Spotlight-V100,
 * .fseventsd, $RECYCLE.BIN e System Volume Information, são ignorados.
 */
@Service
public class DuplicateFileService {

    /**
     * Percorre o diretório informado, identifica arquivos duplicados
     * e copia esses arquivos para um diretório separado.
     *
     * @param sourceDirectory diretório de origem que será analisado
     * @param duplicateDirectory diretório onde os duplicados serão copiados
     * @return mapa contendo o hash e a lista dos arquivos duplicados copiados
     * @throws Exception caso ocorra erro crítico no processamento
     */
    public Map<String, List<String>> findAndCopyDuplicates(String sourceDirectory, String duplicateDirectory) throws Exception {

        Path sourcePath = Paths.get(sourceDirectory);
        Path duplicatePath = Paths.get(duplicateDirectory);

        if (!Files.exists(sourcePath) || !Files.isDirectory(sourcePath)) {
            throw new IllegalArgumentException("Diretório de origem inválido: " + sourceDirectory);
        }

        Files.createDirectories(duplicatePath);

        Map<String, List<Path>> filesByHash = new HashMap<>();

        scanFiles(sourcePath, filesByHash);

        return copyDuplicatedFiles(filesByHash, duplicatePath);
    }

    /**
     * Percorre a árvore de diretórios usando walkFileTree.
     *
     * Essa abordagem é mais segura que Files.walk(), pois permite impedir
     * a entrada em diretórios protegidos antes que o Java tente acessá-los.
     *
     * @param sourcePath diretório base da varredura
     * @param filesByHash mapa onde os arquivos serão agrupados por hash
     * @throws IOException caso ocorra erro geral de navegação
     */
    private void scanFiles(Path sourcePath, Map<String, List<Path>> filesByHash) throws IOException {

        Files.walkFileTree(sourcePath, new SimpleFileVisitor<>() {

            /**
             * Executado antes de entrar em cada diretório.
             *
             * Se o diretório for oculto ou protegido, a subárvore é ignorada.
             */
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {

                if (shouldSkipDirectory(dir)) {
                    System.out.println("Ignorando diretório protegido/oculto: " + dir);
                    return FileVisitResult.SKIP_SUBTREE;
                }

                return FileVisitResult.CONTINUE;
            }

            /**
             * Executado para cada arquivo encontrado.
             *
             * Apenas arquivos regulares são processados.
             */
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {

                try {
                    if (Files.isRegularFile(file)) {
                        String hash = calculateSha256(file);

                        filesByHash
                                .computeIfAbsent(hash, key -> new ArrayList<>())
                                .add(file);
                    }

                } catch (Exception e) {
                    System.err.println("Erro ao processar arquivo: " + file);
                    System.err.println("Motivo: " + e.getMessage());
                }

                return FileVisitResult.CONTINUE;
            }

            /**
             * Executado quando um arquivo ou diretório não pode ser acessado.
             *
             * Em vez de quebrar a aplicação, o caminho é ignorado e a varredura continua.
             */
            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                System.err.println("Ignorando caminho sem permissão: " + file);
                System.err.println("Motivo: " + exc.getMessage());

                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * Copia para o diretório de destino todos os grupos de arquivos duplicados.
     *
     * Cada grupo de duplicados é salvo dentro de uma pasta própria,
     * nomeada com parte do hash SHA-256.
     *
     * @param filesByHash mapa com arquivos agrupados por hash
     * @param duplicatePath diretório onde os duplicados serão copiados
     * @return mapa contendo os arquivos duplicados copiados por hash
     * @throws IOException caso ocorra erro ao criar diretórios ou copiar arquivos
     */
    private Map<String, List<String>> copyDuplicatedFiles(
            Map<String, List<Path>> filesByHash,
            Path duplicatePath
    ) throws IOException {

        Map<String, List<String>> duplicatedFiles = new HashMap<>();

        for (Map.Entry<String, List<Path>> entry : filesByHash.entrySet()) {
            String hash = entry.getKey();
            List<Path> files = entry.getValue();

            if (files.size() <= 1) {
                continue;
            }

            Path groupDirectory = duplicatePath.resolve("grupo-" + hash.substring(0, 12));
            Files.createDirectories(groupDirectory);

            List<String> copiedFiles = new ArrayList<>();

            for (Path file : files) {
                Path targetFile = resolveUniqueFileName(
                        groupDirectory,
                        file.getFileName().toString()
                );

                try {
                    Files.copy(file, targetFile, StandardCopyOption.COPY_ATTRIBUTES);
                    copiedFiles.add(targetFile.toString());

                } catch (IOException e) {
                    System.err.println("Erro ao copiar arquivo duplicado: " + file);
                    System.err.println("Motivo: " + e.getMessage());
                }
            }

            duplicatedFiles.put(hash, copiedFiles);
        }

        return duplicatedFiles;
    }

    /**
     * Verifica se um diretório deve ser ignorado.
     *
     * Regras:
     * - ignora diretórios iniciados com ".";
     * - ignora diretórios protegidos comuns no macOS, Windows e discos externos.
     *
     * Exemplos:
     * - .Trashes
     * - .Spotlight-V100
     * - .fseventsd
     * - System Volume Information
     * - $RECYCLE.BIN
     *
     * @param dir diretório analisado
     * @return true se o diretório deve ser ignorado
     */
    private boolean shouldSkipDirectory(Path dir) {

        Path fileName = dir.getFileName();

        if (fileName == null) {
            return false;
        }

        String name = fileName.toString();

        return name.startsWith(".")
                || name.equalsIgnoreCase("System Volume Information")
                || name.equalsIgnoreCase("$RECYCLE.BIN");
    }

    /**
     * Calcula o hash SHA-256 de um arquivo.
     *
     * O hash é calculado a partir do conteúdo do arquivo.
     *
     * @param file arquivo que terá o hash calculado
     * @return hash SHA-256 em hexadecimal
     * @throws Exception caso ocorra erro de leitura ou algoritmo
     */
    private String calculateSha256(Path file) throws Exception {

        MessageDigest digest = MessageDigest.getInstance("SHA-256");

        try (InputStream inputStream = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int bytesRead;

            while ((bytesRead = inputStream.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
        }

        byte[] hashBytes = digest.digest();

        StringBuilder hexString = new StringBuilder();

        for (byte b : hashBytes) {
            hexString.append(String.format("%02x", b));
        }

        return hexString.toString();
    }

    /**
     * Gera um nome único no diretório de destino.
     *
     * Evita sobrescrever arquivos quando há arquivos duplicados
     * com o mesmo nome.
     *
     * Exemplo:
     * arquivo.pdf
     * arquivo_copy_1.pdf
     * arquivo_copy_2.pdf
     *
     * @param directory diretório de destino
     * @param originalFileName nome original do arquivo
     * @return caminho final único para cópia
     */
    private Path resolveUniqueFileName(Path directory, String originalFileName) {

        Path target = directory.resolve(originalFileName);

        if (!Files.exists(target)) {
            return target;
        }

        String name = originalFileName;
        String extension = "";

        int dotIndex = originalFileName.lastIndexOf(".");

        if (dotIndex > 0) {
            name = originalFileName.substring(0, dotIndex);
            extension = originalFileName.substring(dotIndex);
        }

        int counter = 1;

        while (Files.exists(target)) {
            target = directory.resolve(name + "_copy_" + counter + extension);
            counter++;
        }

        return target;
    }
}