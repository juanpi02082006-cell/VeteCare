package com.Vetecare.app.controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.Vetecare.app.model.Cita;
import com.Vetecare.app.model.Producto;
import com.Vetecare.app.model.Vacuna;
import com.Vetecare.app.repository.CitaRepository;
import com.Vetecare.app.repository.ProductoRepository;
import com.Vetecare.app.repository.VacunaRepository;
import com.Vetecare.app.util.Documentos;

/** HU-10: el administrador exporta reportes de inventario, citas y alertas a Excel y PDF. */
@Controller
@RequestMapping("/reportes")
public class ReporteController {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ProductoRepository productoRepository;
    private final CitaRepository citaRepository;
    private final VacunaRepository vacunaRepository;

    public ReporteController(ProductoRepository productoRepository, CitaRepository citaRepository,
            VacunaRepository vacunaRepository) {
        this.productoRepository = productoRepository;
        this.citaRepository = citaRepository;
        this.vacunaRepository = vacunaRepository;
    }

    @GetMapping
    public String pagina(Model model) {
        LocalDate hoy = LocalDate.now();
        model.addAttribute("desde", hoy.withDayOfMonth(1));
        model.addAttribute("hasta", hoy.withDayOfMonth(hoy.lengthOfMonth()));
        return "reportes";
    }

    @GetMapping("/inventario.{formato}")
    public ResponseEntity<byte[]> inventario(@PathVariable String formato) {
        List<List<Object>> filas = new ArrayList<>();
        for (Producto p : productoRepository.findAllByOrderByNombreAsc()) {
            filas.add(List.of(p.getNombre(), p.getCategoria().getEtiqueta(), p.getPrecio(), p.getStock(),
                    p.getStockMinimo(), fecha(p.getFechaVencimiento()), estado(p)));
        }
        return archivo("inventario", formato, "Inventario", "Productos, stock y vencimientos",
                List.of("Producto", "Categoría", "Precio", "Stock", "Stock mínimo", "Vence", "Estado"), filas);
    }

    @GetMapping("/citas.{formato}")
    public ResponseEntity<byte[]> citas(@PathVariable String formato,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        LocalDate hoy = LocalDate.now();
        LocalDate inicio = desde == null ? hoy.withDayOfMonth(1) : desde;
        LocalDate fin = hasta == null ? hoy.withDayOfMonth(hoy.lengthOfMonth()) : hasta;
        if (fin.isBefore(inicio)) {
            LocalDate cambio = inicio;
            inicio = fin;
            fin = cambio;
        }
        List<List<Object>> filas = new ArrayList<>();
        for (Cita c : citaRepository.buscar(inicio.atStartOfDay(), fin.plusDays(1).atStartOfDay(), null, null, null)) {
            filas.add(List.of(c.getFechaHora().format(FECHA), c.getFechaHora().format(HORA), c.getMascota().getNombre(),
                    c.getMascota().getPropietario().getNombre(), c.getVeterinario().getNombre(), c.getMotivo(),
                    c.getEstado().getEtiqueta()));
        }
        return archivo("citas", formato, "Citas", "Del " + inicio.format(FECHA) + " al " + fin.format(FECHA),
                List.of("Fecha", "Hora", "Mascota", "Propietario", "Veterinario", "Motivo", "Estado"), filas);
    }

    /** Alertas para decidir: reponer, retirar productos y contactar propietarios para refuerzos. */
    @GetMapping("/alertas.{formato}")
    public ResponseEntity<byte[]> alertas(@PathVariable String formato) {
        LocalDate hoy = LocalDate.now();
        List<List<Object>> filas = new ArrayList<>();
        for (Producto p : productoRepository.criticos()) {
            filas.add(List.of("Stock crítico", p.getNombre(), "Quedan " + p.getStock() + " · mínimo " + p.getStockMinimo(), ""));
        }
        for (Producto p : productoRepository.conVencimientoHasta(hoy.plusDays(Producto.DIAS_AVISO_VENCIMIENTO))) {
            filas.add(List.of(p.estaVencido() ? "Producto vencido" : "Próximo a vencer", p.getNombre(),
                    p.getStock() + " en stock", fecha(p.getFechaVencimiento())));
        }
        for (Vacuna v : Vacuna.pendientes(vacunaRepository.findAllByOrderByFechaRefuerzoAsc())) {
            filas.add(List.of(v.isRefuerzoVencido() ? "Refuerzo vencido" : "Refuerzo próximo",
                    v.getMascota().getNombre() + " · " + v.getNombre(),
                    v.getMascota().getPropietario().getNombre() + " · " + v.getMascota().getPropietario().getTelefono(),
                    fecha(v.getFechaRefuerzo())));
        }
        return archivo("alertas", formato, "Alertas", "Inventario y refuerzos de vacunas al " + hoy.format(FECHA),
                List.of("Alerta", "Producto o mascota", "Detalle", "Fecha"), filas);
    }

    private ResponseEntity<byte[]> archivo(String nombre, String formato, String titulo, String subtitulo,
            List<String> encabezados, List<List<Object>> filas) {
        byte[] contenido;
        MediaType tipo;
        switch (formato) {
            case "xlsx" -> {
                contenido = Documentos.excel(titulo, encabezados, filas);
                tipo = XLSX;
            }
            case "pdf" -> {
                contenido = Documentos.pdfTabla(titulo, subtitulo, encabezados, filas);
                tipo = MediaType.APPLICATION_PDF;
            }
            default -> {
                return ResponseEntity.notFound().build();
            }
        }
        String archivo = "vetcare-" + nombre + "-" + LocalDate.now() + "." + formato;
        return ResponseEntity.ok()
                .contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(archivo).build().toString())
                .body(contenido);
    }

    private static String fecha(LocalDate fecha) {
        return fecha == null ? "" : fecha.format(FECHA);
    }

    private static String estado(Producto p) {
        if (p.estaVencido()) {
            return "Vencido";
        }
        if (p.estaCritico()) {
            return p.estaPorVencer() ? "Crítico y por vencer" : "Crítico";
        }
        return p.estaPorVencer() ? "Por vencer" : "OK";
    }
}
