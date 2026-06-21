package br.ufmg.clinical.server;

import br.ufmg.clinical.service.ServicoDadosClinicos;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

public class ManipuladorRequisicao implements Runnable {

    private final Socket socket;
    private final ServicoDadosClinicos servico;

    public ManipuladorRequisicao(Socket socket, ServicoDadosClinicos servico) {
        this.socket = socket;
        this.servico = servico;
    }

    @Override
    public void run() {
        try (socket;
             BufferedReader entrada = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter saida = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {

            String requisicao;
            while ((requisicao = entrada.readLine()) != null) {
                if (requisicao.isBlank()) {
                    saida.println("ERRO|Requisicao vazia");
                    continue;
                }
                saida.println(processar(requisicao.trim()));
            }

        } catch (IOException ex) {
            System.err.println("Erro ao processar requisicao: " + ex.getMessage());
        }
    }

    private String processar(String requisicao) {
        try {
            String[] partes = requisicao.split("\\s+", 3);
            String comando = partes[0].toUpperCase();

            return switch (comando) {
                case "LISTAR" -> {
                    var registros = servico.listarRegistros();
                    String dados = registros.stream()
                            .map(r -> r.formatar())
                            .collect(Collectors.joining("|"));
                    yield "OK|total=" + registros.size() + "|" + dados;
                }
                case "BUSCAR_PACIENTE" -> {
                    if (partes.length < 2) {
                        yield "ERRO|Uso: BUSCAR_PACIENTE <id>";
                    }
                    int id = Integer.parseInt(partes[1]);
                    var registro = servico.buscarPaciente(id);
                    yield registro
                            .map(r -> "OK|" + r.formatar())
                            .orElse("ERRO|Paciente nao encontrado");
                }
                case "BUSCAR_DIAGNOSTICO" -> {
                    if (partes.length < 2) {
                        yield "ERRO|Uso: BUSCAR_DIAGNOSTICO <termo>";
                    }
                    String termo = partes.length == 3 ? partes[2] : partes[1];
                    var registros = servico.buscarPorDiagnostico(termo);
                    String dados = registros.stream()
                            .map(r -> r.formatar())
                            .collect(Collectors.joining("|"));
                    yield "OK|total=" + registros.size() + "|" + dados;
                }
                default -> "ERRO|Comando desconhecido: " + comando;
            };
        } catch (NumberFormatException ex) {
            return "ERRO|Identificador invalido";
        } catch (IOException ex) {
            return "ERRO|Falha ao ler dados: " + ex.getMessage();
        }
    }
}
