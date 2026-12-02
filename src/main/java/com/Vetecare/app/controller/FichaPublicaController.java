package com.Vetecare.app.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import com.Vetecare.app.model.Mascota;
import com.Vetecare.app.model.Vacuna;
import com.Vetecare.app.repository.MascotaRepository;
import com.Vetecare.app.repository.VacunaRepository;

/**
 * Ficha pública a la que lleva el QR del carnet. Es limitada a propósito: muestra la mascota y sus vacunas,
 * nunca los datos del propietario ni la historia clínica (Ley 1581 de 2012).
 */
@Controller
public class FichaPublicaController {

    private final MascotaRepository mascotaRepository;
    private final VacunaRepository vacunaRepository;

    public FichaPublicaController(MascotaRepository mascotaRepository, VacunaRepository vacunaRepository) {
        this.mascotaRepository = mascotaRepository;
        this.vacunaRepository = vacunaRepository;
    }

    @GetMapping("/ficha/{codigo}")
    public String ficha(@PathVariable String codigo, Model model) {
        Mascota mascota = mascotaRepository.findByCodigoPublico(codigo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Vacuna> vacunas = vacunaRepository.findByMascotaIdOrderByFechaAplicacionDesc(mascota.getId());
        model.addAttribute("mascota", mascota);
        model.addAttribute("vacunas", vacunas);
        model.addAttribute("reforzadas", Vacuna.idsReforzadas(vacunas));
        return "ficha";
    }
}
