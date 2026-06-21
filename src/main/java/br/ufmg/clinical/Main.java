package br.ufmg.clinical;

import br.ufmg.clinical.benchmark.BenchmarkVazao;
import br.ufmg.clinical.benchmark.ComparadorVazao;
import br.ufmg.clinical.data.RepositorioDadosClinicos;
import br.ufmg.clinical.server.ServicoMultiThreadPorRequisicao;
import br.ufmg.clinical.server.ServicoPoolThreads;
import br.ufmg.clinical.server.ServicoSingleThread;
import br.ufmg.clinical.service.ServicoDadosClinicos;
import br.ufmg.clinical.service.ServicoDadosClinicosImpl;

import java.io.IOException;
import java.nio.file.Path;

public class Main {

    private static final int PORTA_PADRAO = 9090;
    private static final int TAMANHO_POOL_PADRAO = 16;
    private static final Path ARQUIVO_DADOS = Path.of("dados_clinicos.csv");

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            imprimirUso();
            return;
        }

        ServicoDadosClinicos servico = criarServico(args);

        switch (args[0].toLowerCase()) {
            case "servidor" -> iniciarServidor(args, servico);
            case "benchmark" -> executarBenchmark(args);
            case "comparar" -> ComparadorVazao.executar(criarServico(args), args);
            default -> imprimirUso();
        }
    }

    private static void iniciarServidor(String[] args, ServicoDadosClinicos servico) throws IOException {
        String modo = args.length > 1 ? args[1].toLowerCase() : "pool";
        int porta = args.length > 2 ? Integer.parseInt(args[2]) : PORTA_PADRAO;
        int tamanhoPool = args.length > 3 ? Integer.parseInt(args[3]) : TAMANHO_POOL_PADRAO;

        Runnable servicoRede = criarServicoRede(modo, porta, tamanhoPool, servico);
        Thread threadServidor = new Thread(servicoRede);
        threadServidor.setDaemon(false);
        threadServidor.start();

        System.out.println("Servidor em execucao. Pressione Ctrl+C para encerrar.");
    }

    private static void executarBenchmark(String[] args) throws Exception {
        String host = args.length > 1 ? args[1] : "localhost";
        int porta = args.length > 2 ? Integer.parseInt(args[2]) : PORTA_PADRAO;
        int clientes = args.length > 3 ? Integer.parseInt(args[3]) : 20;
        int requisicoes = args.length > 4 ? Integer.parseInt(args[4]) : 50;
        String requisicao = args.length > 5 ? args[5] : "BUSCAR_PACIENTE 1001";

        BenchmarkVazao.Resultado resultado = BenchmarkVazao.executar(
                "cliente-remoto",
                host,
                porta,
                clientes,
                requisicoes,
                requisicao,
                BenchmarkVazao.ModoConexao.POR_REQUISICAO
        );

        System.out.printf(
                "%s | vazao=%.1f req/s | latencia=%.2f ms | sucesso=%d | falhas=%d%n",
                resultado.modo(),
                resultado.requisicoesPorSegundo(),
                resultado.latenciaMediaMs(),
                resultado.sucesso(),
                resultado.falhas()
        );
    }

    private static ServicoDadosClinicos criarServico(String[] args) {
        int atrasoIo = args.length > 0 && "comparar".equalsIgnoreCase(args[0])
                ? ComparadorVazao.atrasoIoDaConfig(args)
                : 0;
        return new ServicoDadosClinicosImpl(new RepositorioDadosClinicos(ARQUIVO_DADOS, atrasoIo));
    }

    private static Runnable criarServicoRede(
            String modo,
            int porta,
            int tamanhoPool,
            ServicoDadosClinicos servico
    ) throws IOException {
        return switch (modo) {
            case "single", "single-thread" -> new ServicoSingleThread(porta, servico);
            case "thread", "multi-thread", "por-requisicao" -> new ServicoMultiThreadPorRequisicao(porta, servico);
            case "pool", "pool-threads" -> new ServicoPoolThreads(porta, tamanhoPool, servico);
            default -> throw new IllegalArgumentException("Modo desconhecido: " + modo);
        };
    }

    private static void imprimirUso() {
        System.out.println("""
                Uso:
                  java -jar servico-dados-clinicos.jar servidor <modo> [porta] [tamanhoPool]
                    modos: single | thread | pool

                  java -jar servico-dados-clinicos.jar benchmark [host] [porta] [clientes] [req/cliente] [requisicao]

                  java -jar servico-dados-clinicos.jar comparar [clientes] [req/cliente] [repeticoes] [atrasoIoMs] [requisicao]
                    clientes=0 testa niveis 1,5,10,25,50 automaticamente

                Comandos do protocolo (texto, uma linha):
                  LISTAR
                  BUSCAR_PACIENTE <id>
                  BUSCAR_DIAGNOSTICO <termo>
                """);
    }
}
