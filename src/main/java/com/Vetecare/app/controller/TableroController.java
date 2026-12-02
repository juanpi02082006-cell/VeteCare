package com.Vetecare.app.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.Vetecare.app.model.Cita;
import com.Vetecare.app.model.EstadoCita;
import com.Vetecare.app.model.Producto;
import com.Vetecare.app.model.Vacuna;
import com.Vetecare.app.repository.CitaRepository;
import com.Vetecare.app.repository.ProductoRepository;
import com.Vetecare.app.repository.VacunaRepository;

/** HU-09: tablero del Sistema de Soporte a Decisiones para el administrador. */
@Controller
public class TableroController {

    private static final int MESES = 6;
    private static final int MAXIMO_LISTA = 5;
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("es-CO"));

    private final CitaRepository citaRepository;
    private final ProductoRepository productoRepository;
    private final VacunaRepository vacunaRepository;

    public TableroController(CitaRepository citaRepository, ProductoRepository productoRepository,
            VacunaRepository vacunaRepository) {
        this.citaRepository = citaRepository;
        this.productoRepository = productoRepository;
        this.vacunaRepository = vacunaRepository;
    }

    @GetMapping("/tablero")
    public String tablero(Model model) {
        LocalDate hoy = LocalDate.now();
        YearMonth mesActual = YearMonth.from(hoy);
        List<YearMonth> meses = new ArrayList<>();
        for (int i = MESES - 1; i >= 0; i--) {
            meses.add(mesActual.minusMonths(i));
        }
        List<Cita> citas = citaRepository.desde(meses.get(0).atDay(1).atStartOfDay());

        // Citas por mes y estado (gráfica de barras apiladas)
        Map<EstadoCita, long[]> porEstado = new EnumMap<>(EstadoCita.class);
        for (EstadoCita estado : EstadoCita.values()) {
            porEstado.put(estado, new long[MESES]);
        }
        for (Cita cita : citas) {
            int indice = meses.indexOf(YearMonth.from(cita.getFechaHora()));
            if (indice >= 0) {
                porEstado.get(cita.getEstado())[indice]++;
            }
        }

        // Ocupación por veterinario: citas del mes no canceladas
        List<Cita> citasDelMes = citas.stream()
                .filter(c -> YearMonth.from(c.getFechaHora()).equals(mesActual))
                .filter(c -> c.getEstado() != EstadoCita.CANCELADA)
                .toList();
        Map<String, Long> porVeterinario = citasDelMes.stream().collect(Collectors.groupingBy(
                c -> c.getVeterinario().getNombre(), TreeMap::new, Collectors.counting()));

        // Indicadores y alertas
        List<Producto> criticos = productoRepository.criticos();
        List<Producto> vencimientos = productoRepository
                .conVencimientoHasta(hoy.plusDays(Producto.DIAS_AVISO_VENCIMIENTO));
        List<Vacuna> pendientes = Vacuna.pendientes(vacunaRepository.findAllByOrderByFechaRefuerzoAsc());
        List<Cita> proximas = citaRepository.buscar(LocalDateTime.now(), hoy.plusDays(8).atStartOfDay(), null,
                EstadoCita.PROGRAMADA, null);

        model.addAttribute("mesActual", capitalizar(mesActual.format(MES)));
        model.addAttribute("citasMes", citasDelMes.size());
        model.addAttribute("totalCriticos", criticos.size());
        model.addAttribute("totalVencimientos", vencimientos.size());
        model.addAttribute("totalPendientes", pendientes.size());
        model.addAttribute("criticos", criticos.stream().limit(MAXIMO_LISTA).toList());
        model.addAttribute("pendientes", pendientes.stream().limit(MAXIMO_LISTA).toList());
        model.addAttribute("proximas", proximas.stream().limit(MAXIMO_LISTA).toList());

        model.addAttribute("meses", meses.stream().map(m -> capitalizar(m.format(MES))).toList());
        model.addAttribute("serieAtendidas", lista(porEstado.get(EstadoCita.ATENDIDA)));
        model.addAttribute("serieProgramadas", lista(porEstado.get(EstadoCita.PROGRAMADA)));
        model.addAttribute("serieCanceladas", lista(porEstado.get(EstadoCita.CANCELADA)));
        model.addAttribute("veterinarios", new ArrayList<>(porVeterinario.keySet()));
        model.addAttribute("citasPorVeterinario", new ArrayList<>(porVeterinario.values()));
        return "tablero";
    }

    private static List<Long> lista(long[] valores) {
        List<Long> lista = new ArrayList<>();
        for (long v : valores) {
            lista.add(v);
        }
        return lista;
    }

    private static String capitalizar(String texto) {
        return texto.substring(0, 1).toUpperCase() + texto.substring(1).replace(".", "");
    }
}
