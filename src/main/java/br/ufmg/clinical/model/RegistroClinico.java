package br.ufmg.clinical.model;

public record RegistroClinico(
        int idPaciente,
        String nome,
        int idade,
        String diagnostico,
        String dataConsulta,
        String medico
) {
    public String formatar() {
        return String.format(
                "id=%d;nome=%s;idade=%d;diagnostico=%s;data=%s;medico=%s",
                idPaciente, nome, idade, diagnostico, dataConsulta, medico
        );
    }
}
