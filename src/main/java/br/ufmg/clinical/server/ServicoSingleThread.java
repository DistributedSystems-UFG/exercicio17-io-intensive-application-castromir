package br.ufmg.clinical.server;

import br.ufmg.clinical.service.ServicoDadosClinicos;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class ServicoSingleThread implements Runnable {

    private final ServerSocket serverSocket;
    private final ServicoDadosClinicos servico;
    private volatile boolean ativo = true;

    public ServicoSingleThread(int porta, ServicoDadosClinicos servico) throws IOException {
        this.serverSocket = new ServerSocket(porta);
        this.servico = servico;
    }

    @Override
    public void run() {
        if (!modoSilencioso()) {
            System.out.println("Servico single-thread iniciado na porta " + serverSocket.getLocalPort());
        }

        try {
            while (ativo) {
                Socket cliente = serverSocket.accept();
                new ManipuladorRequisicao(cliente, servico).run();
            }
        } catch (IOException ex) {
            if (ativo) {
                System.err.println("Erro no servico single-thread: " + ex.getMessage());
            }
        }
    }

    public void parar() {
        ativo = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
    }

    private static boolean modoSilencioso() {
        return Boolean.getBoolean("clinical.quiet");
    }
}
