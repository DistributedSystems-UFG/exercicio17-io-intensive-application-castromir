package br.ufmg.clinical.server;

import br.ufmg.clinical.service.ServicoDadosClinicos;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class ServicoMultiThreadPorRequisicao implements Runnable {

    private final ServerSocket serverSocket;
    private final ServicoDadosClinicos servico;
    private volatile boolean ativo = true;

    public ServicoMultiThreadPorRequisicao(int porta, ServicoDadosClinicos servico) throws IOException {
        this.serverSocket = new ServerSocket(porta);
        this.servico = servico;
    }

    @Override
    public void run() {
        if (!modoSilencioso()) {
            System.out.println("Servico multi-thread (thread por requisicao) iniciado na porta "
                    + serverSocket.getLocalPort());
        }

        try {
            while (ativo) {
                Socket cliente = serverSocket.accept();
                Thread thread = new Thread(new ManipuladorRequisicao(cliente, servico));
                thread.start();
            }
        } catch (IOException ex) {
            if (ativo) {
                System.err.println("Erro no servico multi-thread por requisicao: " + ex.getMessage());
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
