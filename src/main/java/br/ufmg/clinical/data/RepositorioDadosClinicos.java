package br.ufmg.clinical.data;

import br.ufmg.clinical.model.RegistroClinico;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class RepositorioDadosClinicos {

    private final Path caminhoArquivo;
    private final int atrasoIoMs;

    public RepositorioDadosClinicos(Path caminhoArquivo) {
        this(caminhoArquivo, 0);
    }

    public RepositorioDadosClinicos(Path caminhoArquivo, int atrasoIoMs) {
        this.caminhoArquivo = caminhoArquivo;
        this.atrasoIoMs = Math.max(0, atrasoIoMs);
    }

    public List<RegistroClinico> lerTodos() throws IOException {
        return lerRegistros();
    }

    public Optional<RegistroClinico> buscarPorId(int idPaciente) throws IOException {
        return lerRegistros().stream()
                .filter(r -> r.idPaciente() == idPaciente)
                .findFirst();
    }

    public List<RegistroClinico> buscarPorDiagnostico(String termo) throws IOException {
        String termoNormalizado = termo.toLowerCase();
        return lerRegistros().stream()
                .filter(r -> r.diagnostico().toLowerCase().contains(termoNormalizado))
                .toList();
    }

    private List<RegistroClinico> lerRegistros() throws IOException {
        List<RegistroClinico> registros = new ArrayList<>();

        try (InputStream in = abrirArquivo();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {

            reader.readLine(); // cabecalho

            String linha;
            while ((linha = reader.readLine()) != null) {
                if (linha.isBlank()) {
                    continue;
                }
                registros.add(parseLinha(linha));
            }
        }

        simularLatenciaDisco();

        return registros;
    }

    private void simularLatenciaDisco() throws IOException {
        if (atrasoIoMs <= 0) {
            return;
        }
        try {
            Thread.sleep(atrasoIoMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Leitura interrompida", ex);
        }
    }

    private InputStream abrirArquivo() throws IOException {
        if (Files.exists(caminhoArquivo)) {
            return Files.newInputStream(caminhoArquivo);
        }

        InputStream recurso = getClass().getClassLoader().getResourceAsStream("dados_clinicos.csv");
        if (recurso == null) {
            throw new IOException("Arquivo de dados clinicos nao encontrado: " + caminhoArquivo);
        }
        return recurso;
    }

    private RegistroClinico parseLinha(String linha) {
        String[] campos = linha.split(",", -1);
        return new RegistroClinico(
                Integer.parseInt(campos[0].trim()),
                campos[1].trim(),
                Integer.parseInt(campos[2].trim()),
                campos[3].trim(),
                campos[4].trim(),
                campos[5].trim()
        );
    }
}
