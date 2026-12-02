package com.Vetecare.app.controller;

import java.security.Principal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.Vetecare.app.model.Cita;
import com.Vetecare.app.model.EstadoCita;
import com.Vetecare.app.model.Mascota;
import com.Vetecare.app.model.Propietario;
import com.Vetecare.app.model.Vacuna;
import com.Vetecare.app.repository.CitaRepository;
import com.Vetecare.app.repository.MascotaRepository;
import com.Vetecare.app.repository.UsuarioRepository;
import com.Vetecare.app.repository.VacunaRepository;
import com.Vetecare.app.util.Documentos;

/**
 * HU-11: el propietario consulta solo sus mascotas y sus citas, y descarga el carnet con QR (RN-09).
 */
@Controller
@RequestMapping("/mi-cuenta")
public class MiCuentaController {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final UsuarioRepository usuarioRepository;
    private final MascotaRepository mascotaRepository;
    private final CitaRepository citaRepository;
    private final VacunaRepository vacunaRepository;

    public MiCuentaController(UsuarioRepository usuarioRepository, MascotaRepository mascotaRepository,
            CitaRepository citaRepository, VacunaRepository vacunaRepository) {
        this.usuarioRepository = usuarioRepository;
        this.mascotaRepository = mascotaRepository;
        this.citaRepository = citaRepository;
        this.vacunaRepository = vacunaRepository;
    }

    @GetMapping("/mascotas")
    public String mascotas(Principal principal, Model model) {
        Propietario propietario = propietarioActual(principal);
        List<Mascota> mascotas = propietario == null ? List.of()
                : mascotaRepository.findByPropietarioIdOrderByNombreAsc(propietario.getId());
        Map<Long, List<Vacuna>> vacunas = new HashMap<>();
        List<Vacuna> todas = new ArrayList<>();
        for (Mascota m : mascotas) {
            List<Vacuna> deLaMascota = vacunaRepository.findByMascotaIdOrderByFechaAplicacionDesc(m.getId());
            vacunas.put(m.getId(), deLaMascota);
            todas.addAll(deLaMascota);
        }
        model.addAttribute("mascotas", mascotas);
        model.addAttribute("vacunas", vacunas);
        model.addAttribute("reforzadas", Vacuna.idsReforzadas(todas));
        return "mi-cuenta/mascotas";
    }

    @GetMapping("/citas")
    public String citas(Principal principal, Model model) {
        Propietario propietario = propietarioActual(principal);
        List<Cita> citas = propietario == null ? List.of() : citaRepository.dePropietario(propietario.getId());
        LocalDateTime ahora = LocalDateTime.now();
        List<Cita> proximas = citas.stream()
                .filter(c -> c.getEstado() == EstadoCita.PROGRAMADA && !c.getFechaHora().isBefore(ahora))
                .sorted((a, b) -> a.getFechaHora().compareTo(b.getFechaHora()))
                .toList();
        model.addAttribute("proximas", proximas);
        model.addAttribute("historial", citas.stream().filter(c -> !proximas.contains(c)).toList());
        return "mi-cuenta/citas";
    }

    /** Carnet PDF con un QR que lleva a la ficha pública limitada de la mascota. */
    @GetMapping("/mascotas/{id}/carnet.pdf")
    @Transactional
    public ResponseEntity<byte[]> carnet(@PathVariable Long id, Principal principal) {
        Mascota mascota = mascotaDelPropietario(id, principal);
        if (mascota.getCodigoPublico() == null) {
            mascota.setCodigoPublico(UUID.randomUUID().toString());
            mascotaRepository.save(mascota);
        }
        String urlFicha = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/ficha/{codigo}").buildAndExpand(mascota.getCodigoPublico()).toUriString();

        Map<String, String> datos = new LinkedHashMap<>();
        datos.put("Mascota", mascota.getNombre());
        datos.put("Especie", mascota.getEspecie().getEtiqueta());
        datos.put("Raza", mascota.getRaza());
        datos.put("Sexo", mascota.getSexo().getEtiqueta());
        datos.put("Nacimiento", mascota.getFechaNacimiento() == null ? null : mascota.getFechaNacimiento().format(FECHA));
        datos.put("Propietario", mascota.getPropietario().getNombre());

        List<Vacuna> lista = vacunaRepository.findByMascotaIdOrderByFechaAplicacionDesc(id);
        Set<Long> reforzadas = Vacuna.idsReforzadas(lista);
        List<List<Object>> filas = new ArrayList<>();
        for (Vacuna v : lista) {
            filas.add(List.of(v.getNombre(), v.getFechaAplicacion().format(FECHA), v.getFechaRefuerzo().format(FECHA),
                    v.getVeterinario().getNombre(), estadoRefuerzo(v, reforzadas)));
        }

        byte[] pdf = Documentos.pdfCarnet(mascota.getNombre(), datos, Documentos.qrPng(urlFicha, 360),
                "Escanea para ver la ficha de vacunas", List.of("Vacuna", "Aplicada", "Refuerzo", "Veterinario", "Estado"),
                filas);
        String archivo = "carnet-" + mascota.getNombre().toLowerCase().replaceAll("[^a-z0-9]+", "-") + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(archivo).build().toString())
                .body(pdf);
    }

    /** RN-09 / AC-027: si la mascota no es del propietario con sesión, se niega el acceso (403). */
    private Mascota mascotaDelPropietario(Long id, Principal principal) {
        Propietario propietario = propietarioActual(principal);
        Mascota mascota = mascotaRepository.findById(id).orElse(null);
        if (propietario == null || mascota == null || !mascota.getPropietario().getId().equals(propietario.getId())) {
            throw new AccessDeniedException("La mascota no pertenece a esta cuenta");
        }
        return mascota;
    }

    private Propietario propietarioActual(Principal principal) {
        return usuarioRepository.findByCorreo(principal.getName()).map(u -> u.getPropietario()).orElse(null);
    }

    static String estadoRefuerzo(Vacuna v, Set<Long> reforzadas) {
        if (reforzadas.contains(v.getId())) {
            return "Reforzada";
        }
        if (v.isRefuerzoVencido()) {
            return "Refuerzo vencido";
        }
        return v.isRefuerzoProximo() ? "Refuerzo próximo" : "Al día";
    }
}
