package br.ufmg.clinical.benchmark;

import br.ufmg.clinical.server.ServicoMultiThreadPorRequisicao;
import br.ufmg.clinical.server.ServicoPoolThreads;
import br.ufmg.clinical.server.ServicoSingleThread;
import br.ufmg.clinical.service.ServicoDadosClinicos;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class ComparadorVazao {

    @FunctionalInterface
    public interface ServicoFactory {
        Runnable criar(int porta, ServicoDadosClinicos servico) throws IOException;
    }

    private record Configuracao(
            int[] niveisClientes,
            int requisicoesPorCliente,
            int repeticoes,
            int warmupRequisicoes,
            int tamanhoPool,
            int atrasoIoMs,
            String requisicao
    ) {}

    private record Medicao(
            String modo,
            int clientes,
            BenchmarkVazao.ModoConexao modoConexao,
            BenchmarkVazao.Estatistica estatistica
    ) {}

    public static void executar(ServicoDadosClinicos servico, String[] args) throws Exception {
        System.setProperty("clinical.quiet", "true");
        Configuracao config = parseConfig(args);

        System.out.println("=".repeat(72));
        System.out.println("  COMPARACAO DE VAZAO - SERVICO DE DADOS CLINICOS");
        System.out.println("=".repeat(72));
        System.out.printf("Requisicao: %s%n", config.requisicao());
        System.out.printf("Req/cliente: %d | Repeticoes: %d | Warmup: %d req | Atraso I/O: %d ms%n",
                config.requisicoesPorCliente(), config.repeticoes(), config.warmupRequisicoes(), config.atrasoIoMs());
        System.out.printf("Pool (modo pool): %d threads%n", config.tamanhoPool());
        System.out.println();

        Map<String, ServicoFactory> modos = new LinkedHashMap<>();
        modos.put("single-thread", (porta, s) -> new ServicoSingleThread(porta, s));
        modos.put("thread-por-requisicao", (porta, s) -> new ServicoMultiThreadPorRequisicao(porta, s));
        modos.put("pool-threads", (porta, s) -> new ServicoPoolThreads(porta, config.tamanhoPool(), s));

        List<Medicao> medicoes = new ArrayList<>();

        for (BenchmarkVazao.ModoConexao modoConexao : BenchmarkVazao.ModoConexao.values()) {
            System.out.println("-".repeat(72));
            System.out.printf("  Modo de conexao: %s%n", rotuloConexao(modoConexao));
            System.out.println("-".repeat(72));
            imprimirCabecalhoTabela();

            for (int clientes : config.niveisClientes()) {
                for (var entry : modos.entrySet()) {
                    Medicao medicao = medirModo(
                            entry.getKey(),
                            entry.getValue(),
                            servico,
                            clientes,
                            config,
                            modoConexao
                    );
                    medicoes.add(medicao);
                    imprimirLinhaTabela(medicao, baseline(medicoes, clientes, modoConexao));
                }
                System.out.println();
            }
        }

        imprimirResumo(medicoes, config);
        imprimirAnalise(medicoes);
    }

    private static Medicao medirModo(
            String modo,
            ServicoFactory factory,
            ServicoDadosClinicos servico,
            int clientes,
            Configuracao config,
            BenchmarkVazao.ModoConexao modoConexao
    ) throws Exception {
        int porta = encontrarPortaLivre();
        Runnable servicoRede = factory.criar(porta, servico);
        Thread threadServidor = new Thread(servicoRede);
        threadServidor.start();
        TimeUnit.MILLISECONDS.sleep(400);

        try {
            BenchmarkVazao.executar(
                    modo,
                    "localhost",
                    porta,
                    Math.min(clientes, 4),
                    config.warmupRequisicoes(),
                    config.requisicao(),
                    modoConexao
            );

            BenchmarkVazao.Estatistica estatistica = BenchmarkVazao.executarComRepeticoes(
                    modo,
                    "localhost",
                    porta,
                    clientes,
                    config.requisicoesPorCliente(),
                    config.requisicao(),
                    modoConexao,
                    config.repeticoes()
            );

            return new Medicao(modo, clientes, modoConexao, estatistica);
        } finally {
            encerrarServico(servicoRede);
            threadServidor.join(3_000);
            TimeUnit.MILLISECONDS.sleep(200);
        }
    }

    private static void imprimirCabecalhoTabela() {
        System.out.printf(
                "%-24s %8s %12s %12s %12s %10s %8s%n",
                "Modo", "Clientes", "Vazao media", "Vazao min", "Vazao max", "Lat. media", "Speedup"
        );
    }

    private static void imprimirLinhaTabela(Medicao medicao, double baseline) {
        BenchmarkVazao.Estatistica e = medicao.estatistica();
        double speedup = baseline > 0 ? e.vazaoMedia() / baseline : 1.0;
        System.out.printf(
                "%-24s %8d %10.1f/s %10.1f/s %10.1f/s %8.2f ms %7.2fx%n",
                medicao.modo(),
                medicao.clientes(),
                e.vazaoMedia(),
                e.vazaoMin(),
                e.vazaoMax(),
                e.latenciaMediaMs(),
                speedup
        );
    }

    private static double baseline(List<Medicao> medicoes, int clientes, BenchmarkVazao.ModoConexao modoConexao) {
        return medicoes.stream()
                .filter(m -> m.modo().equals("single-thread")
                        && m.clientes() == clientes
                        && m.modoConexao() == modoConexao)
                .map(m -> m.estatistica().vazaoMedia())
                .findFirst()
                .orElse(1.0);
    }

    private static void imprimirResumo(List<Medicao> medicoes, Configuracao config) {
        System.out.println("=".repeat(72));
        System.out.println("  RESUMO POR CENARIO (maior vazao media)");
        System.out.println("=".repeat(72));

        for (BenchmarkVazao.ModoConexao modoConexao : BenchmarkVazao.ModoConexao.values()) {
            System.out.printf("%n[%s]%n", rotuloConexao(modoConexao));
            for (int clientes : config.niveisClientes()) {
                Medicao melhor = medicoes.stream()
                        .filter(m -> m.clientes() == clientes && m.modoConexao() == modoConexao)
                        .max(Comparator.comparingDouble(m -> m.estatistica().vazaoMedia()))
                        .orElseThrow();

                Medicao pior = medicoes.stream()
                        .filter(m -> m.clientes() == clientes && m.modoConexao() == modoConexao)
                        .min(Comparator.comparingDouble(m -> m.estatistica().vazaoMedia()))
                        .orElseThrow();

                double single = medicoes.stream()
                        .filter(m -> m.modo().equals("single-thread")
                                && m.clientes() == clientes
                                && m.modoConexao() == modoConexao)
                        .mapToDouble(m -> m.estatistica().vazaoMedia())
                        .findFirst()
                        .orElse(0);

                System.out.printf(
                        "  %2d clientes -> melhor: %-24s (%.1f req/s) | pior: %-24s (%.1f req/s) | single: %.1f req/s%n",
                        clientes,
                        melhor.modo(),
                        melhor.estatistica().vazaoMedia(),
                        pior.modo(),
                        pior.estatistica().vazaoMedia(),
                        single
                );
            }
        }
    }

    private static void imprimirAnalise(List<Medicao> medicoes) {
        System.out.println();
        System.out.println("=".repeat(72));
        System.out.println("  ANALISE");
        System.out.println("=".repeat(72));
        System.out.println("""
                  - single-thread: atende uma conexao por vez; vazao cai conforme clientes aumentam.
                  - thread-por-requisicao: paraleliza conexoes, mas criar/destruir threads tem custo.
                  - pool-threads: reutiliza threads; em carga alta tende a ser mais estavel que criar threads.

                  Conexao POR_REQUISICAO simula clientes que abrem/fecham socket a cada consulta
                  (tipico de comparacao entre os tres modelos). Conexao PERSISTENTE mede carga com
                  keep-alive (menos overhead de rede, mais requisicoes por thread no servidor).
                """);

        int maxClientes = medicoes.stream()
                .filter(m -> m.modoConexao() == BenchmarkVazao.ModoConexao.POR_REQUISICAO)
                .mapToInt(Medicao::clientes)
                .max()
                .orElse(0);

        Medicao cargaAlta = medicoes.stream()
                .filter(m -> m.modoConexao() == BenchmarkVazao.ModoConexao.POR_REQUISICAO)
                .filter(m -> m.clientes() == maxClientes)
                .filter(m -> !m.modo().equals("single-thread"))
                .max(Comparator.comparingDouble(m -> m.estatistica().vazaoMedia()))
                .orElse(null);

        if (cargaAlta != null) {
            Medicao singleAlta = medicoes.stream()
                    .filter(m -> m.modo().equals("single-thread")
                            && m.clientes() == cargaAlta.clientes()
                            && m.modoConexao() == BenchmarkVazao.ModoConexao.POR_REQUISICAO)
                    .findFirst()
                    .orElse(null);

            if (singleAlta != null) {
                double ganho = cargaAlta.estatistica().vazaoMedia() / singleAlta.estatistica().vazaoMedia();
                System.out.printf(
                        "  Em %d clientes (conexao por requisicao), %s foi ~%.1fx mais rapido que single-thread.%n",
                        cargaAlta.clientes(),
                        cargaAlta.modo(),
                        ganho
                );
            }
        }
        System.out.println("=".repeat(72));
    }

    private static String rotuloConexao(BenchmarkVazao.ModoConexao modo) {
        return switch (modo) {
            case POR_REQUISICAO -> "POR REQUISICAO (nova conexao TCP a cada consulta)";
            case PERSISTENTE -> "PERSISTENTE (uma conexao por cliente, varias consultas)";
        };
    }

    private static Configuracao parseConfig(String[] args) {
        int clientesArg = args.length > 1 ? Integer.parseInt(args[1]) : 0;
        int requisicoes = args.length > 2 ? Integer.parseInt(args[2]) : 30;
        int repeticoes = args.length > 3 ? Integer.parseInt(args[3]) : 3;
        int atrasoIo = args.length > 4 ? Integer.parseInt(args[4]) : 2;
        String requisicao = args.length > 5 ? args[5] : "BUSCAR_PACIENTE 1001";

        int[] niveis = clientesArg > 0
                ? new int[]{clientesArg}
                : new int[]{1, 5, 10, 25, 50};

        return new Configuracao(niveis, requisicoes, repeticoes, 5, 16, atrasoIo, requisicao);
    }

    public static int atrasoIoDaConfig(String[] args) {
        return args.length > 4 ? Integer.parseInt(args[4]) : 2;
    }

    private static int encontrarPortaLivre() throws IOException {
        try (var socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static void encerrarServico(Runnable servico) {
        if (servico instanceof ServicoSingleThread s) {
            s.parar();
        } else if (servico instanceof ServicoMultiThreadPorRequisicao s) {
            s.parar();
        } else if (servico instanceof ServicoPoolThreads s) {
            s.parar();
        }
    }
}
