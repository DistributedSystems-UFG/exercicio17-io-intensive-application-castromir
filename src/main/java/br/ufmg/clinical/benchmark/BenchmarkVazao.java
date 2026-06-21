package br.ufmg.clinical.benchmark;

import br.ufmg.clinical.client.ClienteDadosClinicos;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class BenchmarkVazao {

    public enum ModoConexao {
        PERSISTENTE,
        POR_REQUISICAO
    }

    public record Resultado(
            String modo,
            int clientes,
            int requisicoesPorCliente,
            ModoConexao modoConexao,
            long tempoTotalMs,
            int sucesso,
            int falhas,
            double requisicoesPorSegundo,
            double latenciaMediaMs
    ) {
        public int totalRequisicoes() {
            return clientes * requisicoesPorCliente;
        }
    }

    public record Estatistica(
            String modo,
            int clientes,
            ModoConexao modoConexao,
            double vazaoMedia,
            double vazaoMin,
            double vazaoMax,
            double latenciaMediaMs,
            int repeticoes
    ) {}

    public static Resultado executar(
            String modo,
            String host,
            int porta,
            int clientes,
            int requisicoesPorCliente,
            String requisicao,
            ModoConexao modoConexao
    ) throws InterruptedException, ExecutionException {

        ExecutorService poolClientes = Executors.newFixedThreadPool(clientes);
        List<Callable<List<Long>>> tarefas = new ArrayList<>();

        for (int i = 0; i < clientes; i++) {
            final int indiceCliente = i;
            tarefas.add(() -> executarCliente(host, porta, requisicoesPorCliente, requisicao, indiceCliente, modoConexao));
        }

        long inicio = System.nanoTime();
        List<Future<List<Long>>> resultados = poolClientes.invokeAll(tarefas);
        long fim = System.nanoTime();

        poolClientes.shutdown();
        poolClientes.awaitTermination(2, TimeUnit.MINUTES);

        int sucesso = 0;
        int falhas = 0;
        List<Long> latencias = new ArrayList<>();

        for (Future<List<Long>> future : resultados) {
            List<Long> tempos = future.get();
            for (Long tempo : tempos) {
                if (tempo >= 0) {
                    sucesso++;
                    latencias.add(tempo);
                } else {
                    falhas++;
                }
            }
        }

        long tempoTotalMs = TimeUnit.NANOSECONDS.toMillis(fim - inicio);
        int totalRequisicoes = clientes * requisicoesPorCliente;
        double requisicoesPorSegundo = tempoTotalMs == 0
                ? totalRequisicoes
                : (totalRequisicoes * 1000.0) / tempoTotalMs;

        double latenciaMediaMs = latencias.isEmpty()
                ? 0
                : latencias.stream().mapToLong(Long::longValue).average().orElse(0);

        return new Resultado(
                modo,
                clientes,
                requisicoesPorCliente,
                modoConexao,
                tempoTotalMs,
                sucesso,
                falhas,
                requisicoesPorSegundo,
                latenciaMediaMs
        );
    }

    public static Estatistica executarComRepeticoes(
            String modo,
            String host,
            int porta,
            int clientes,
            int requisicoesPorCliente,
            String requisicao,
            ModoConexao modoConexao,
            int repeticoes
    ) throws InterruptedException, ExecutionException {

        double[] vazoes = new double[repeticoes];
        double[] latencias = new double[repeticoes];

        for (int i = 0; i < repeticoes; i++) {
            Resultado resultado = executar(modo, host, porta, clientes, requisicoesPorCliente, requisicao, modoConexao);
            if (resultado.falhas() > 0) {
                throw new IllegalStateException(
                        "Benchmark com falhas: " + resultado.falhas() + " de " + resultado.totalRequisicoes());
            }
            vazoes[i] = resultado.requisicoesPorSegundo();
            latencias[i] = resultado.latenciaMediaMs();
        }

        Arrays.sort(vazoes);
        double vazaoMin = vazoes[0];
        double vazaoMax = vazoes[vazoes.length - 1];
        double vazaoMedia = Arrays.stream(vazoes).average().orElse(0);
        double latenciaMedia = Arrays.stream(latencias).average().orElse(0);

        return new Estatistica(modo, clientes, modoConexao, vazaoMedia, vazaoMin, vazaoMax, latenciaMedia, repeticoes);
    }

    private static List<Long> executarCliente(
            String host,
            int porta,
            int requisicoes,
            String requisicaoBase,
            int indiceCliente,
            ModoConexao modoConexao
    ) {
        List<Long> latencias = new ArrayList<>(requisicoes);

        if (modoConexao == ModoConexao.PERSISTENTE) {
            try (ClienteDadosClinicos cliente = new ClienteDadosClinicos(host, porta)) {
                for (int i = 0; i < requisicoes; i++) {
                    latencias.add(enviarMedindo(cliente, requisicaoBase, indiceCliente, i));
                }
            } catch (IOException ex) {
                for (int i = latencias.size(); i < requisicoes; i++) {
                    latencias.add(-1L);
                }
            }
        } else {
            for (int i = 0; i < requisicoes; i++) {
                try (ClienteDadosClinicos cliente = new ClienteDadosClinicos(host, porta)) {
                    latencias.add(enviarMedindo(cliente, requisicaoBase, indiceCliente, i));
                } catch (IOException ex) {
                    latencias.add(-1L);
                }
            }
        }

        return latencias;
    }

    private static long enviarMedindo(
            ClienteDadosClinicos cliente,
            String requisicaoBase,
            int indiceCliente,
            int indiceRequisicao
    ) {
        String requisicao = alternarRequisicao(requisicaoBase, indiceCliente, indiceRequisicao);
        long inicio = System.nanoTime();
        try {
            String resposta = cliente.enviar(requisicao);
            long tempoMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio);
            return resposta.startsWith("OK") ? tempoMs : -1L;
        } catch (IOException ex) {
            return -1L;
        }
    }

    private static String alternarRequisicao(String requisicaoBase, int indiceCliente, int indiceRequisicao) {
        if (requisicaoBase.startsWith("BUSCAR_PACIENTE")) {
            int id = 1001 + ((indiceCliente + indiceRequisicao) % 20);
            return "BUSCAR_PACIENTE " + id;
        }
        if (requisicaoBase.startsWith("BUSCAR_DIAGNOSTICO")) {
            String[] termos = {"Hipertensao", "Diabetes", "Asma", "Anemia", "Enxaqueca"};
            return "BUSCAR_DIAGNOSTICO " + termos[(indiceCliente + indiceRequisicao) % termos.length];
        }
        return requisicaoBase;
    }
}
