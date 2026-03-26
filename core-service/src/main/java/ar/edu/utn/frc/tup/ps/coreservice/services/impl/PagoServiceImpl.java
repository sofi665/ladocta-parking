package ar.edu.utn.frc.tup.ps.coreservice.services.impl;
import ar.edu.utn.frc.tup.ps.coreservice.config.QrGenerator;
import ar.edu.utn.frc.tup.ps.coreservice.dto.PagoCreacionDTO;
import ar.edu.utn.frc.tup.ps.coreservice.dto.PagoDTO;

import ar.edu.utn.frc.tup.ps.coreservice.dto.NotificacionCreateDTO;
import ar.edu.utn.frc.tup.ps.coreservice.dto.UserInfoDTO;
import ar.edu.utn.frc.tup.ps.coreservice.dto.PagoHistorialDto;
import ar.edu.utn.frc.tup.ps.coreservice.entities.*;
import ar.edu.utn.frc.tup.ps.coreservice.repositories.*;
import ar.edu.utn.frc.tup.ps.coreservice.services.*;
import ar.edu.utn.frc.tup.ps.coreservice.utils.EmailTemplateUtil;
import com.mercadopago.MercadoPagoConfig;
import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.*;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;


import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PagoServiceImpl implements PagoService {

    private final PagoRepository pagoRepository;
    private final MetodoPagoRepository metodoPagoRepository;
    private final TicketRepository ticketRepository;
    private final AbonoMensualRepository abonoRepository;
    private final ModelMapper modelMapper;
    private final QrGenerator qrGenerator;
    private final EmailService emailService;
    private final NotificacionService notificacionService;
    private final UserServiceClient userServiceClient;
    private final NotificacionInAppService notificacionInAppService;


    @Value("${mercadopago.access-token}")
    private String mpAccessToken;

    @Value("${ladocta.admin-email:admin@ladoctaparking.com}")
    private String adminEmail;


    // ============================================================
    // ===============        CREAR PAGO        ====================
    // ============================================================
    @Override
    @Transactional
    public PagoDTO crearPago(PagoCreacionDTO dto) {

        Ticket ticket = ticketRepository.findById(dto.getTicketId())
                .orElseThrow(() -> new RuntimeException("Ticket no encontrado"));

        MetodoPago metodoPago = metodoPagoRepository.findById(dto.getMetodoPagoId())
                .orElseThrow(() -> new RuntimeException("Método de pago no encontrado"));

        if (ticket.getMontoTotal() == null) {
            throw new RuntimeException("No se puede crear el pago sin monto.");
        }

        Pago pago = new Pago();
        pago.setTicket(ticket);
        pago.setMetodoPago(metodoPago);
        pago.setMonto(ticket.getMontoTotal());
        pago.setFechaPago(LocalDateTime.now());

        String qrUrl = null;
        String qrBase64 = null;

        // ------------------------- EFECTIVO -------------------------
        if ("Efectivo".equalsIgnoreCase(metodoPago.getNombre())) {

            pago.setEstado(EstadoPago.COMPLETADO);
            pago = pagoRepository.save(pago);

            ticket.setEstado(EstadoTicket.PAGADO);
            ticketRepository.save(ticket);

            enviarEmailYNotificacionPagoTicket(pago, ticket);

            // 🟢 Notificación interna (CLIENTE)
            if (ticket.getUsuarioId() != null) {
                notificacionInAppService.crear(
                        ticket.getUsuarioId(),
                        "CLIENTE",
                        "Tu pago fue registrado correctamente."
                );
            }
        }

        // ---------------------- MERCADO PAGO -----------------------
        else if ("Mercado Pago".equalsIgnoreCase(metodoPago.getNombre())) {

            pago.setEstado(EstadoPago.PENDIENTE);
            pago = pagoRepository.save(pago);

            try {
                qrUrl = generarLinkMercadoPago(pago);
                qrBase64 = qrGenerator.generateBase64(qrUrl);
            } catch (Exception e) {
                throw new RuntimeException("Error generando link de Mercado Pago: " + e.getMessage(), e);
            }


        }

        PagoDTO pagoDTOResponse = mapToDto(pago);
        pagoDTOResponse.setQrUrl(qrUrl);
        pagoDTOResponse.setQrBase64(qrBase64);
        pagoDTOResponse.setAlias("ladoctaparking.mp");

        return pagoDTOResponse;
    }


    // ============================================================
    // ========== EMAIL Y NOTIFICACIÓN — TICKET PAGO ===============
    // ============================================================
    private void enviarEmailYNotificacionPagoTicket(Pago pago, Ticket ticket) {

        Long usuarioId = ticket.getUsuarioId();
        String email = null;

        if (usuarioId != null) {
            try {
                UserInfoDTO u = userServiceClient.obtenerUsuarioPorId(usuarioId);
                if (u != null) email = u.getEmail();
            } catch (Exception ignored) {}
        }

        // ============================================================
        //  🟠 TICKET SIN EMAIL → notificar solo al administrador
        // ============================================================
        if (email == null || email.isBlank()) {

            String cuerpo = EmailTemplateUtil.plantillaLaDocta(
                    "Pago recibido (ticket sin usuario)",
                    "Un ticket sin cuenta registrada realizó un pago.",
                    """
                    <p><b>Ticket:</b> %s</p>
                    <p><b>Monto:</b> $%s</p>
                    <p><b>Fecha:</b> %s</p>
                    """.formatted(
                            ticket.getCodigoUnico(),
                            pago.getMonto(),
                            pago.getFechaPago()
                    )
            );

            notificacionService.crear(
                    NotificacionCreateDTO.builder()
                            .destinatario(adminEmail)
                            .asunto("💰 Pago registrado (ticket sin usuario)")
                            .cuerpo(cuerpo)
                            .tipo("PAGO_TICKET_SIN_EMAIL")
                            .usuarioId(null)
                            .enviarAhora(true)
                            .build()
            );

            log.info("📩 Ticket sin email → Notificado solo administrador");
            return;
        }

        // ============================================================
        //  🟢 TICKET CON EMAIL → enviar mail + notificación
        // ============================================================
        String html = EmailTemplateUtil.plantillaLaDocta(
                "Pago recibido",
                "Tu pago del ticket fue procesado correctamente.",
                """
                <p><b>Ticket:</b> %s</p>
                <p><b>Monto:</b> $%s</p>
                <p><b>Fecha:</b> %s</p>
                """.formatted(
                        ticket.getCodigoUnico(),
                        pago.getMonto(),
                        pago.getFechaPago()
                )
        );

        emailService.sendEmail(email, "💰 Pago confirmado - LaDoctaParking", html);

        notificacionService.crear(
                NotificacionCreateDTO.builder()
                        .destinatario(email)
                        .asunto("💰 Pago confirmado")
                        .cuerpo(html)
                        .tipo("PAGO_TICKET")
                        .usuarioId(usuarioId)
                        .enviarAhora(true)
                        .build()
        );
    }


    // ============================================================
    // =============== MERCADO PAGO — GENERACIÓN QR ===============
    // ============================================================
    private String generarLinkMercadoPago(Pago pago) throws MPException, MPApiException {

        log.info("🟢 Generando preferencia para Ticket #" + pago.getTicket().getCodigoUnico());


        if (pago.getMonto() == null || pago.getMonto().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("El monto del pago debe ser mayor que 0.");
        }

        BigDecimal unitPrice = pago.getMonto().setScale(2, RoundingMode.HALF_UP);

        MercadoPagoConfig.setAccessToken(mpAccessToken);
        PreferenceClient client = new PreferenceClient();

        PreferenceItemRequest item = PreferenceItemRequest.builder()
                .title("Pago Ticket #" + pago.getTicket().getCodigoUnico())
                .quantity(1)
                .unitPrice(unitPrice)
                .currencyId("ARS")
                .build();

        // ============================
        // BACK URLS PARA REDIRECCIÓN
        // ============================
        PreferenceBackUrlsRequest backUrls = PreferenceBackUrlsRequest.builder()
                .success("http://localhost:4200/pago-exitoso")
                .failure("http://localhost:4200/pago-fallido")
                .pending("http://localhost:4200/pago-pendiente")
                .build();

        // ============================
        // REQUEST A MERCADO PAGO
        // ============================
        PreferenceRequest request = PreferenceRequest.builder()
                .items(List.of(item))
                .backUrls(backUrls)
                .notificationUrl("https://sensuously-recreational-nisha.ngrok-free.dev/api/pagos/webhook")
                .externalReference(String.valueOf(pago.getId()))
                .build();

        try {
            Preference preference = client.create(request);
            return preference.getInitPoint();

        } catch (MPApiException e) {
            log.error("❌ Error Mercado Pago TICKET - status: {}, response: {}",
                    e.getStatusCode(),
                    e.getApiResponse() != null ? e.getApiResponse().getContent() : "null",
                    e
            );
            throw e;

        } catch (MPException e) {
            log.error("❌ Error SDK Mercado Pago TICKET", e);
            throw e;
        }
    }


    // ============================================================
    // =============== COMPLETAR PAGO MANUAL ======================
    // ============================================================
    @Override
    @Transactional
    public PagoDTO completarPago(Long pagoId) {

        Pago pago = pagoRepository.findById(pagoId)
                .orElseThrow(() -> new EntityNotFoundException("Pago no encontrado"));

        pago.setEstado(EstadoPago.COMPLETADO);
        pagoRepository.save(pago);

        Ticket ticket = pago.getTicket();
        if (ticket != null) {
            ticket.setEstado(EstadoTicket.PAGADO);
            ticketRepository.save(ticket);
            enviarEmailYNotificacionPagoTicket(pago, ticket);
            if (ticket.getUsuarioId() != null) {
                notificacionInAppService.crear(
                        ticket.getUsuarioId(),
                        "CLIENTE",
                        "Tu pago fue confirmado."
                );
            }

        }

        return mapToDto(pago);
    }


    // ============================================================
    // ===============   PAGO PARA ABONOS      ====================
    // ============================================================
    @Override
    public PagoDTO crearPagoAbono(Long abonoId, Long metodoPagoId) {

        AbonoMensual abono = abonoRepository.findById(abonoId)
                .orElseThrow(() -> new RuntimeException("Abono no encontrado"));

        MetodoPago metodoPago = metodoPagoRepository.findById(metodoPagoId)
                .orElseThrow(() -> new RuntimeException("Método de pago no encontrado"));


        Pago pendiente = pagoRepository
                .findTopByAbono_IdAndEstadoOrderByFechaPagoDesc(abonoId, EstadoPago.PENDIENTE);

        if (pendiente != null) {
            String link = generarLinkMercadoPagoAbono(pendiente);
            PagoDTO dto = mapToDto(pendiente);
            dto.setQrUrl(link);
            return dto;
        }

        Pago nuevo = new Pago();
        nuevo.setAbono(abono);
        nuevo.setMetodoPago(metodoPago);
        nuevo.setMonto(abono.getTarifa().getMontoMensual());
        nuevo.setEstado(EstadoPago.PENDIENTE);
        nuevo.setFechaPago(LocalDateTime.now());
        nuevo = pagoRepository.save(nuevo);

        String link = generarLinkMercadoPagoAbono(nuevo);
        PagoDTO dto = mapToDto(nuevo);
        dto.setQrUrl(link);
        return dto;
    }


    private String generarLinkMercadoPagoAbono(Pago pago) {

        try {
            log.info("🟢 Generando preferencia MP para Abono #" + pago.getAbono().getId());

            com.mercadopago.MercadoPagoConfig.setAccessToken(mpAccessToken);
            PreferenceClient client = new PreferenceClient();

            PreferenceItemRequest item = PreferenceItemRequest.builder()
                    .title("Renovación Abono #" + pago.getAbono().getId())
                    .quantity(1)
                    .unitPrice(pago.getMonto().setScale(2, RoundingMode.HALF_UP))
                    .currencyId("ARS")
                    .build();

            PreferenceRequest request = PreferenceRequest.builder()
                    .items(List.of(item))
                    .notificationUrl("https://sensuously-recreational-nisha.ngrok-free.dev/api/pagos/webhook")
                    .externalReference(String.valueOf(pago.getId()))
                    .build();

            Preference pref = client.create(request);
            return pref.getInitPoint();

        } catch (Exception e) {
            throw new RuntimeException("Error al generar preferencia de abono", e);
        }
    }


    // ============================================================
    // =============== CONFIRMAR PAGO ABONO =======================
    // ============================================================
    @Override
    @Transactional
    public void confirmarPagoAbono(Long abonoId) {

        AbonoMensual abono = abonoRepository.findById(abonoId)
                .orElseThrow(() -> new EntityNotFoundException("Abono no encontrado"));

        abono.setEstado(AbonoMensual.EstadoAbono.ACTIVO);
        abonoRepository.save(abono);

        Pago pago = pagoRepository.getByAbono_Id(abonoId);
        pago.setEstado(EstadoPago.COMPLETADO);
        pagoRepository.save(pago);

        log.info("✅ Abono #" + abonoId + " marcado como pagado y activo.");
    }


    // ============================================================
    // =============== PROCESAR WEBHOOK MP ========================
    // ============================================================
    // ============================================================
// =============== PROCESAR WEBHOOK MP ========================
// ============================================================
    @Override
    @Transactional
    public void procesarWebhook(Map<String, Object> body, String type, String idTopic)
            throws MPException, MPApiException {

        log.info("📩 Webhook MercadoPago recibido: type={}, idTopic={}, body={}", type, idTopic, body);

        if (type == null || !"payment".equalsIgnoreCase(type)) {
            log.info("🔎 Webhook ignorado, type={}", type);
            return;
        }

        String paymentIdStr = null;

        if (body != null && body.get("data") instanceof Map<?, ?> dataMap) {
            Object idObj = dataMap.get("id");
            if (idObj != null) {
                paymentIdStr = idObj.toString();
            }
        }

        if (paymentIdStr == null && idTopic != null) {
            paymentIdStr = idTopic;
        }

        if (paymentIdStr == null) {
            log.warn("⚠ No se pudo determinar el paymentId desde el webhook.");
            return;
        }

        log.info("🔎 Consultando pago MP id={}", paymentIdStr);

        MercadoPagoConfig.setAccessToken(mpAccessToken);
        PaymentClient client = new PaymentClient();
        Payment payment = client.get(Long.valueOf(paymentIdStr));

        log.info("🔎 Payment MP obtenido: id={}, status={}, externalReference={}",
                payment.getId(), payment.getStatus(), payment.getExternalReference());

        if (!"approved".equalsIgnoreCase(payment.getStatus())) {
            log.info("ℹ Payment {} no está aprobado (status={}), no se actualiza nada.",
                    payment.getId(), payment.getStatus());
            return;
        }

        Long pagoId = Long.valueOf(payment.getExternalReference());
        Pago pago = pagoRepository.findById(pagoId)
                .orElseThrow(() -> new RuntimeException("Pago no encontrado para id=" + pagoId));

        pago.setEstado(EstadoPago.COMPLETADO);
        pago.setFechaPago(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        pagoRepository.save(pago);

        log.info("💲 Pago #{} marcado como COMPLETADO por webhook.", pagoId);

        if (pago.getTicket() != null) {
            Ticket ticket = pago.getTicket();

            if (ticket.getEstado() != EstadoTicket.PAGADO) {
                ticket.setEstado(EstadoTicket.PAGADO);
                ticketRepository.save(ticket);

                log.info("✅ Ticket #{} marcado como PAGADO por webhook.", ticket.getId());

                enviarEmailYNotificacionPagoTicket(pago, ticket);

                if (ticket.getUsuarioId() != null) {
                    notificacionInAppService.crear(
                            ticket.getUsuarioId(),
                            "CLIENTE",
                            "Tu pago fue confirmado automáticamente por Mercado Pago."
                    );
                }
            }
        }

        if (pago.getAbono() != null) {
            AbonoMensual abono = pago.getAbono();

            if (abono.getEstado() != AbonoMensual.EstadoAbono.ACTIVO) {
                abono.setEstado(AbonoMensual.EstadoAbono.ACTIVO);
                abonoRepository.save(abono);
                log.info("✅ Abono #{} marcado como ACTIVO por webhook.", abono.getId());
            }
        }
    }


    @Override
    public List<PagoHistorialDto> getPagosByUsuario(Long usuarioId) {
        var pagos = pagoRepository.findByTicket_UsuarioIdOrAbono_UsuarioIdOrderByFechaPagoDesc(
                usuarioId, usuarioId
        );

        return pagos.stream()
                .map(this::toHistorialDTO)
                .toList();
    }


    // ============================================================
    // =============== CONSULTAS Y MAPEOS =========================
    // ============================================================
    @Override
    public List<PagoDTO> obtenerPagosPorTicket(Long ticketId) {
        return pagoRepository.findByTicketId(ticketId)
                .stream()
                .map(p -> modelMapper.map(p, PagoDTO.class))
                .toList();
    }

    @Override
    public List<PagoDTO> obtenerTodosLosPagos() {
        return pagoRepository.findAll()
                .stream()
                .map(p -> modelMapper.map(p, PagoDTO.class))
                .toList();
    }

    @Override
    public Optional<PagoDTO> obtenerPagoPorId(Long id) {
        return pagoRepository.findById(id)
                .map(p -> modelMapper.map(p, PagoDTO.class));
    }

    @Override
    public List<MetodoPago> obtenerMetodosPago() {
        return metodoPagoRepository.findAll();
    }


    private PagoDTO mapToDto(Pago pago) {
        PagoDTO dto = new PagoDTO();
        dto.setId(pago.getId());
        dto.setTicketId(pago.getTicket() != null ? pago.getTicket().getId() : null);
        dto.setMetodoPagoNombre(pago.getMetodoPago() != null ? pago.getMetodoPago().getNombre() : null);
        dto.setMonto(pago.getMonto());
        dto.setFechaPago(pago.getFechaPago());
        dto.setEstado(pago.getEstado().name());
        return dto;
    }
    private PagoHistorialDto toHistorialDTO(Pago pago) {

        PagoHistorialDto dto = new PagoHistorialDto();
        dto.setId(pago.getId());
        dto.setFechaPago(pago.getFechaPago());
        dto.setMonto(pago.getMonto());
        dto.setEstado(pago.getEstado().name());
        dto.setMetodoPago(pago.getMetodoPago().getNombre());


        if (pago.getTicket() != null) {
            dto.setTicketId(pago.getTicket().getId());
            dto.setTicketCodigo(pago.getTicket().getCodigoUnico());
            dto.setPatente(pago.getTicket().getPatente());
        }


        if (pago.getAbono() != null) {
            dto.setAbonoId(pago.getAbono().getId());

            var inicio = pago.getAbono().getFechaInicio();
            String mes = inicio.getMonth().getDisplayName(TextStyle.FULL, new Locale("es"));
            dto.setAbonoMes(mes.substring(0, 1).toUpperCase() + mes.substring(1) + " " + inicio.getYear());
            dto.setPatente(pago.getAbono().getPatente());
        }

        return dto;
    }
}
