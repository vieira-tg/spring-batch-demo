package com.exemplo.importacaofinanceira.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.context.annotation.Profile;

import java.util.List;

/**
 * API apenas de consulta do estado das execuções.
 */
@RestController
@RequestMapping("/api")
@Profile("!gerador")
public class ExecucaoController {

    private final ConsultaExecucoesService consultaService;

    public ExecucaoController(ConsultaExecucoesService consultaService) {
        this.consultaService = consultaService;
    }

    @GetMapping("/execucoes")
    public List<ExecucaoResumo> listarExecucoes(
            @RequestParam(name = "limite", defaultValue = "20") int limite) {
        return consultaService.listarExecucoes(limite);
    }

    @GetMapping("/execucoes/{id}")
    public ExecucaoDetalhe buscarExecucao(@PathVariable("id") long id) {
        return consultaService.buscarExecucao(id);
    }

    @GetMapping("/relatorios")
    public List<RelatorioResumo> listarRelatorios(
            @RequestParam(name = "limite", defaultValue = "20") int limite) {
        return consultaService.listarRelatorios(limite);
    }
}
