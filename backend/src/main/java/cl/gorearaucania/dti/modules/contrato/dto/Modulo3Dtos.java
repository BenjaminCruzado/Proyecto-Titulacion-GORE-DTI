package cl.gorearaucania.dti.modules.contrato.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class Modulo3Dtos {
    private Modulo3Dtos() {}

    public record Pagina<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {}
    public record CatalogoEstado(int id, String nombre, int orden) {}
    public record CatalogoTipoContrato(int id, String nombre, String descripcion, boolean activo) {}
    public record Proveedor(int id, String rut, String razonSocial, String correoContacto) {}
    public record ProveedorM3Dto(int idProveedor, String rut, String razonSocial, String correoContacto) {}
    public record ProveedorRequest(@NotBlank @Size(max=30) String rut,
            @NotBlank @Size(max=150) String razonSocial, @Email @Size(max=100) String correoContacto) {}

    public record LicitacionRequest(String numeroLicitacionId, String nombreLicitacion, Integer idEstadoLicitacion,
            String urlExpedienteDigital, LocalDate fechaPublicacion, LocalDate fechaCierre, LocalDate fechaAdjudicacion,
            LocalDate fechaResolucionAdjudicacion, String numeroResolucionAdjudicacion,
            BigDecimal presupuestoEstimado, BigDecimal montoAdjudicado) {}
    public record Licitacion(Integer id, String numeroLicitacionId, String nombreLicitacion, String estado,
            Integer idEstadoLicitacion, String urlExpedienteDigital, LocalDate fechaPublicacion, LocalDate fechaCierre,
            LocalDate fechaAdjudicacion, LocalDate fechaResolucionAdjudicacion,
            String numeroResolucionAdjudicacion, BigDecimal presupuestoEstimado, BigDecimal montoAdjudicado,
            Integer idFuncionarioRegistro, Instant fechaRegistro, Integer idContrato, String numeroContrato,
            Long idExpedienteOrigen,List<ContratoRelacionado> contratos,boolean habilitada) {
        public Licitacion(Integer id,String numeroLicitacionId,String nombreLicitacion,String estado,Integer idEstadoLicitacion,String urlExpedienteDigital,
                LocalDate fechaPublicacion,LocalDate fechaCierre,LocalDate fechaAdjudicacion,LocalDate fechaResolucionAdjudicacion,
                String numeroResolucionAdjudicacion,BigDecimal presupuestoEstimado,BigDecimal montoAdjudicado,Integer idFuncionarioRegistro,
                Instant fechaRegistro,Integer idContrato,String numeroContrato,Long idExpedienteOrigen,List<ContratoRelacionado> contratos){
            this(id,numeroLicitacionId,nombreLicitacion,estado,idEstadoLicitacion,urlExpedienteDigital,fechaPublicacion,fechaCierre,fechaAdjudicacion,
                    fechaResolucionAdjudicacion,numeroResolucionAdjudicacion,presupuestoEstimado,montoAdjudicado,idFuncionarioRegistro,fechaRegistro,
                    idContrato,numeroContrato,idExpedienteOrigen,contratos,true);
        }
        public Licitacion(Integer id,String numeroLicitacionId,String nombreLicitacion,String estado,Integer idEstadoLicitacion,String urlExpedienteDigital,
                LocalDate fechaPublicacion,LocalDate fechaCierre,LocalDate fechaAdjudicacion,LocalDate fechaResolucionAdjudicacion,
                String numeroResolucionAdjudicacion,BigDecimal presupuestoEstimado,BigDecimal montoAdjudicado,Integer idFuncionarioRegistro,
                Instant fechaRegistro,Integer idContrato,String numeroContrato){
            this(id,numeroLicitacionId,nombreLicitacion,estado,idEstadoLicitacion,urlExpedienteDigital,fechaPublicacion,fechaCierre,
                    fechaAdjudicacion,fechaResolucionAdjudicacion,numeroResolucionAdjudicacion,presupuestoEstimado,montoAdjudicado,
                    idFuncionarioRegistro,fechaRegistro,idContrato,numeroContrato,null,List.of(),true);
        }
    }

    public record ContratoRequest(String numeroContrato, String nombreContrato, Integer idTipoContrato,
            Integer idProveedor, BigDecimal montoTotal, LocalDate fechaInicio, LocalDate fechaTermino,
            Integer idLicitacion, Integer idContratoOrigen, Boolean permiteRenovacion, Integer diasAlertaContrato,
            String estadoContrato,String tipoRelacionOrigen) {
        public ContratoRequest(String numeroContrato,String nombreContrato,Integer idTipoContrato,Integer idProveedor,BigDecimal montoTotal,
                LocalDate fechaInicio,LocalDate fechaTermino,Integer idLicitacion,Integer idContratoOrigen,Boolean permiteRenovacion,
                Integer diasAlertaContrato,String estadoContrato){this(numeroContrato,nombreContrato,idTipoContrato,idProveedor,montoTotal,fechaInicio,
                    fechaTermino,idLicitacion,idContratoOrigen,permiteRenovacion,diasAlertaContrato,estadoContrato,null);}
    }
    public record Contrato(Integer id, String numeroContrato, String nombreContrato, Integer idTipoContrato,
            String tipoContrato, Integer idProveedor, String rutProveedor, String razonSocialProveedor,
            String correoProveedor, BigDecimal montoTotal, LocalDate fechaInicio, LocalDate fechaTermino,
            Integer idLicitacion, String numeroLicitacionId, String nombreLicitacion,
            Integer idContratoOrigen, String numeroContratoOrigen,String tipoRelacionOrigen, Boolean permiteRenovacion,
            Integer diasAlertaContrato, String estadoContrato, Integer idFuncionarioRegistro,
            Instant fechaRegistro, List<ContratoRelacionado> contratosPosteriores,Long idExpedienteOrigen,boolean habilitada) {
        public Contrato(Integer id,String numeroContrato,String nombreContrato,Integer idTipoContrato,String tipoContrato,Integer idProveedor,
                String rutProveedor,String razonSocialProveedor,String correoProveedor,BigDecimal montoTotal,LocalDate fechaInicio,LocalDate fechaTermino,
                Integer idLicitacion,String numeroLicitacionId,String nombreLicitacion,Integer idContratoOrigen,String numeroContratoOrigen,
                Boolean permiteRenovacion,Integer diasAlertaContrato,String estadoContrato,Integer idFuncionarioRegistro,Instant fechaRegistro,
                List<ContratoRelacionado> contratosPosteriores){
            this(id,numeroContrato,nombreContrato,idTipoContrato,tipoContrato,idProveedor,rutProveedor,razonSocialProveedor,correoProveedor,montoTotal,
                    fechaInicio,fechaTermino,idLicitacion,numeroLicitacionId,nombreLicitacion,idContratoOrigen,numeroContratoOrigen,null,permiteRenovacion,
                    diasAlertaContrato,estadoContrato,idFuncionarioRegistro,fechaRegistro,contratosPosteriores,null,true);
        }
        public Contrato(Integer id,String numeroContrato,String nombreContrato,Integer idTipoContrato,String tipoContrato,Integer idProveedor,
                String rutProveedor,String razonSocialProveedor,String correoProveedor,BigDecimal montoTotal,LocalDate fechaInicio,LocalDate fechaTermino,
                Integer idLicitacion,String numeroLicitacionId,String nombreLicitacion,Integer idContratoOrigen,String numeroContratoOrigen,String tipoRelacionOrigen,
                Boolean permiteRenovacion,Integer diasAlertaContrato,String estadoContrato,Integer idFuncionarioRegistro,Instant fechaRegistro,
                List<ContratoRelacionado> contratosPosteriores,Long idExpedienteOrigen){
            this(id,numeroContrato,nombreContrato,idTipoContrato,tipoContrato,idProveedor,rutProveedor,razonSocialProveedor,correoProveedor,montoTotal,
                    fechaInicio,fechaTermino,idLicitacion,numeroLicitacionId,nombreLicitacion,idContratoOrigen,numeroContratoOrigen,tipoRelacionOrigen,
                    permiteRenovacion,diasAlertaContrato,estadoContrato,idFuncionarioRegistro,fechaRegistro,contratosPosteriores,idExpedienteOrigen,true);
        }
    }
    public record ContratoRelacionado(Integer id, String numeroContrato, String nombreContrato,
            LocalDate fechaInicio, LocalDate fechaTermino, String estado) {}

    public record GarantiaRequest(String tipoGarantia, String otroInstrumento, String codigoDocumento,
            String entidadEmisora, BigDecimal montoGarantizado, LocalDate fechaVencimiento,
            Integer diasAlertaGarantia, String estadoGarantia) {}
    public record Garantia(Integer id, Integer idContrato, String tipoGarantia, String otroInstrumento,
            String codigoDocumento, String entidadEmisora, BigDecimal montoGarantizado,
            LocalDate fechaVencimiento, Integer diasAlertaGarantia, String estadoGarantia,
            long diasRestantes,boolean habilitada) {
        public Garantia(Integer id,Integer idContrato,String tipoGarantia,String otroInstrumento,String codigoDocumento,String entidadEmisora,
                BigDecimal montoGarantizado,LocalDate fechaVencimiento,Integer diasAlertaGarantia,String estadoGarantia,long diasRestantes){
            this(id,idContrato,tipoGarantia,otroInstrumento,codigoDocumento,entidadEmisora,montoGarantizado,fechaVencimiento,diasAlertaGarantia,estadoGarantia,diasRestantes,true);
        }
    }

    public record Alerta(Long id, String tipoEvento, String categoria, String prioridad,
            Integer idLicitacion, String numeroLicitacionId, Integer idContrato, String numeroContrato,
            Integer idGarantia, String codigoGarantia, LocalDate fechaReferencia, Instant fechaGeneracion,
            String titulo, String motivo, String estado, Instant revisadaEn, Instant resueltaEn,
            String notaResolucion) {}
    public record ConfiguracionAlertas(int diasAnticipacionCierreLicitacion,int diasAnticipacionContrato,int diasAnticipacionGarantia,Instant actualizadoEn) {
        public ConfiguracionAlertas(int diasAnticipacionCierreLicitacion,Instant actualizadoEn){this(diasAnticipacionCierreLicitacion,60,30,actualizadoEn);}
    }
    public record ConfiguracionAlertasRequest(Integer diasAnticipacionCierreLicitacion,Integer diasAnticipacionContrato,Integer diasAnticipacionGarantia) {
        public ConfiguracionAlertasRequest(Integer diasAnticipacionCierreLicitacion){this(diasAnticipacionCierreLicitacion,null,null);}
    }
    public record ResumenAlertas(long total,long vencidas) {}
    public record HabilitarRequest(boolean habilitada) {}
    public record ResolverAlertaRequest(String nota) {}
}
