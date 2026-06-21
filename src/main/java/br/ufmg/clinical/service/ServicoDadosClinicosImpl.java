package br.ufmg.clinical.service;

import br.ufmg.clinical.data.RepositorioDadosClinicos;
import br.ufmg.clinical.model.RegistroClinico;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public class ServicoDadosClinicosImpl implements ServicoDadosClinicos {

    private final RepositorioDadosClinicos repositorio;

    public ServicoDadosClinicosImpl(RepositorioDadosClinicos repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<RegistroClinico> listarRegistros() throws IOException {
        return repositorio.lerTodos();
    }

    @Override
    public Optional<RegistroClinico> buscarPaciente(int idPaciente) throws IOException {
        return repositorio.buscarPorId(idPaciente);
    }

    @Override
    public List<RegistroClinico> buscarPorDiagnostico(String termo) throws IOException {
        return repositorio.buscarPorDiagnostico(termo);
    }
}
