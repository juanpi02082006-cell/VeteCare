package com.Vetecare.app.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.Vetecare.app.config.RazaApiClient;
import com.Vetecare.app.model.Especie;

/** HU-12: buscador manual de razas para el veterinario. */
@Controller
public class RazaController {

    private final RazaApiClient razaApiClient;

    public RazaController(RazaApiClient razaApiClient) {
        this.razaApiClient = razaApiClient;
    }

    @GetMapping("/razas")
    public String buscar(@RequestParam(required = false) Especie especie, @RequestParam(required = false) String raza,
            Model model) {
        Especie elegida = especie == Especie.GATO ? Especie.GATO : Especie.PERRO;
        if (raza != null) {
            model.addAttribute("resultado", razaApiClient.buscar(elegida, raza));
        }
        model.addAttribute("especie", elegida);
        model.addAttribute("raza", raza);
        return "razas";
    }
}
