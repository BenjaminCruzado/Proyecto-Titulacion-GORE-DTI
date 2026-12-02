package cl.gorearaucania.dti.modules.contrato.dto;

import java.util.List;

public final class GoogleDriveDtos {
    private GoogleDriveDtos() {}
    public record Estado(boolean conectado, String correoGoogle, String estado) {}
    public record Carpeta(String id, String nombre) {}
    public record Carpetas(String raizNombre, List<Carpeta> carpetas, String nextPageToken) {}
    public record Seleccion(String id, String nombre, boolean valida) {}
    public record Miga(String id, String nombre) {}
    public record ElementoDrive(String id, String nombre, String tipoMime, String fechaModificacion,
                                String tamanoBytes, boolean carpeta, boolean accesoDirecto,
                                String tipoDestinoAccesoDirecto) {}
    public record PaginaContenido(Miga carpetaActual, List<Miga> ruta, List<ElementoDrive> elementos,
                                  String nextPageToken, boolean busquedaIncompleta) {}
    public record ReferenciaPagina(int pagina, String texto, String origen, String estado, String mensajeError,
                                   String faseError, Long duracionMillis) {
        public ReferenciaPagina(int pagina, String texto, String origen, String estado, String mensajeError) {
            this(pagina, texto, origen, estado, mensajeError, null, null);
        }
        public ReferenciaPagina(int pagina, String texto) {
            this(pagina, texto, "DIGITAL", "EXTRAIDO", null);
        }
    }
    public record ResultadoDocumento(String id, String nombre, String tipoMime, String tamanoBytes,
                                     String estado, String texto, Integer cantidadPaginas, List<ReferenciaPagina> paginas,
                                     boolean textoTruncado, String mensajeError, Integer paginaSiguiente, String faseError,
                                     String huellaContenido, Long duracionMillis, String fechaModificacionDrive,
                                     String revisionDrive, String md5Drive, String fechaDescarga, String fechaExtraccion) {
        public ResultadoDocumento(String id,String nombre,String tipoMime,String tamanoBytes,String estado,String texto,
                Integer cantidadPaginas,List<ReferenciaPagina> paginas,boolean textoTruncado,String mensajeError,
                Integer paginaSiguiente,String faseError,String huellaContenido,Long duracionMillis,String fechaModificacionDrive,
                String revisionDrive,String md5Drive){
            this(id,nombre,tipoMime,tamanoBytes,estado,texto,cantidadPaginas,paginas,textoTruncado,mensajeError,paginaSiguiente,
                    faseError,huellaContenido,duracionMillis,fechaModificacionDrive,revisionDrive,md5Drive,null,null);
        }
        public ResultadoDocumento(String id,String nombre,String tipoMime,String tamanoBytes,String estado,String texto,
                Integer cantidadPaginas,List<ReferenciaPagina> paginas,boolean textoTruncado,String mensajeError,
                Integer paginaSiguiente,String faseError,String huellaContenido,Long duracionMillis){
            this(id,nombre,tipoMime,tamanoBytes,estado,texto,cantidadPaginas,paginas,textoTruncado,mensajeError,
                    paginaSiguiente,faseError,huellaContenido,duracionMillis,null,null,null);
        }
        public ResultadoDocumento(String id, String nombre, String tipoMime, String tamanoBytes,
                String estado, String texto, Integer cantidadPaginas, List<ReferenciaPagina> paginas,
                boolean textoTruncado, String mensajeError, Integer paginaSiguiente, String faseError) {
            this(id, nombre, tipoMime, tamanoBytes, estado, texto, cantidadPaginas, paginas, textoTruncado,
                    mensajeError, paginaSiguiente, faseError, null, null);
        }
        public ResultadoDocumento(String id, String nombre, String tipoMime, String tamanoBytes,
                String estado, String texto, Integer cantidadPaginas, List<ReferenciaPagina> paginas,
                boolean textoTruncado, String mensajeError, Integer paginaSiguiente, String faseError,
                String huellaContenido) {
            this(id, nombre, tipoMime, tamanoBytes, estado, texto, cantidadPaginas, paginas, textoTruncado,
                    mensajeError, paginaSiguiente, faseError, huellaContenido, null);
        }
        public ResultadoDocumento(String id, String nombre, String tipoMime, String tamanoBytes,
                String estado, String texto, Integer cantidadPaginas, List<ReferenciaPagina> paginas,
                boolean textoTruncado, String mensajeError) {
            this(id, nombre, tipoMime, tamanoBytes, estado, texto, cantidadPaginas, paginas, textoTruncado,
                    mensajeError, null, null, null, null);
        }
    }
    public record ResultadoProcesamiento(String carpetaId, String carpetaNombre,
                                         List<ResultadoDocumento> documentos, boolean limiteDocumentosAlcanzado,
                                         boolean limiteTiempoAlcanzado, boolean busquedaIncompleta) {}
    public record EstadoTrabajo(String jobId, String estado, String carpetaId, String carpetaNombre,
                                int documentosDescubiertos, int documentosCompletados, int documentosPendientes,
                                Integer porcentaje, boolean descubrimientoCompleto, boolean limiteDocumentosAlcanzado,
                                boolean limiteTiempoAlcanzado, boolean busquedaIncompleta, String mensaje, String actualizado) {}
    public record PaginaResultadosTrabajo(String jobId, int pagina, int tamano, long total,
                                          List<ResultadoDocumento> documentos) {}
}
