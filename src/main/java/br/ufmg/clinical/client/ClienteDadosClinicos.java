package br.ufmg.clinical.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ClienteDadosClinicos implements AutoCloseable {

    private final Socket socket;
    private final BufferedReader entrada;
    private final PrintWriter saida;

    public ClienteDadosClinicos(String host, int porta) throws IOException {
        this.socket = new Socket(host, porta);
        this.entrada = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.saida = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
    }

    public String enviar(String requisicao) throws IOException {
        saida.println(requisicao);
        String resposta = entrada.readLine();
        if (resposta == null) {
            throw new IOException("Conexao encerrada pelo servidor");
        }
        return resposta;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
