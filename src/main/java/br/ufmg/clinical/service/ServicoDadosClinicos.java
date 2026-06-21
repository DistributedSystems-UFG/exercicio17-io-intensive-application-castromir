package br.ufmg.clinical.service;

import br.ufmg.clinical.model.RegistroClinico;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public interface ServicoDadosClinicos {

    List<RegistroClinico> listarRegistros() throws IOException;

    Optional<RegistroClinico> buscarPaciente(int idPaciente) throws IOException;

    List<RegistroClinico> buscarPorDiagnostico(String termo) throws IOException;
}
