package br.ufmg.clinical.server;

import br.ufmg.clinical.service.ServicoDadosClinicos;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ServicoPoolThreads implements Runnable {

    private final ServerSocket serverSocket;
    private final ExecutorService pool;
    private final ServicoDadosClinicos servico;
    private volatile boolean ativo = true;

    public ServicoPoolThreads(int porta, int tamanhoPool, ServicoDadosClinicos servico) throws IOException {
        this.serverSocket = new ServerSocket(porta);
        this.pool = Executors.newFixedThreadPool(tamanhoPool);
        this.servico = servico;
    }

    @Override
    public void run() {
        if (!modoSilencioso()) {
            System.out.println("Servico multi-thread (pool de threads) iniciado na porta "
                    + serverSocket.getLocalPort());
        }

        try {
            while (ativo) {
                Socket cliente = serverSocket.accept();
                pool.execute(new ManipuladorRequisicao(cliente, servico));
            }
        } catch (IOException ex) {
            if (ativo) {
                System.err.println("Erro no servico com pool de threads: " + ex.getMessage());
            }
            pool.shutdown();
        }
    }

    public void parar() {
        ativo = false;
        pool.shutdown();
        try {
            serverSocket.close();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        } catch (IOException | InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean modoSilencioso() {
        return Boolean.getBoolean("clinical.quiet");
    }
}
