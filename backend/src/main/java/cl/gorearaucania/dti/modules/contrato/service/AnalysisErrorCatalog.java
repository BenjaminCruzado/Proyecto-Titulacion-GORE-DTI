package cl.gorearaucania.dti.modules.contrato.service;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/** Stable RF-CON-01 error stages, public messages and safe technical details. */
public final class AnalysisErrorCatalog {
    private AnalysisErrorCatalog() {}

    public enum Stage {
        RECUPERACION_DOCUMENTOS, VALIDACION_DOCUMENTO, LECTURA_EXTRACCION,
        CONSTRUCCION_CONTEXTO, PLANIFICACION_FRAGMENTOS, PREPARACION_SOLICITUD, CONFIGURACION_PROVEEDOR,
        REGISTRO_INTERACCION, SOLICITUD_PROVEEDOR, SELECCION_INICIAL, VALIDACION_RESPUESTA,
        CONSOLIDACION, PERSISTENCIA, CHECKPOINT, FINALIZACION
    }

    public record Failure(String code, Stage stage, String userMessage, String suggestedAction,
                          String exceptionType, String rootCauseType, String technicalDetail, Integer httpStatus) {}

    static final class RequestPayloadTooLargeException extends RuntimeException {
        RequestPayloadTooLargeException(int actualBytes,int maximumBytes){super("La solicitud preparada excede el límite local de " + maximumBytes + " bytes (" + actualBytes + " bytes)." );}
    }
    static final class RequestInputTokensExceededException extends RuntimeException {
        final int estimated,maximum;
        RequestInputTokensExceededException(int estimated,int maximum){super("La solicitud preparada estima " + estimated + " tokens de entrada y excede el límite seguro de " + maximum + ".");this.estimated=estimated;this.maximum=maximum;}
    }
    static final class InputBudgetExceededException extends RuntimeException {
        final Integer limit,requested;
        InputBudgetExceededException(Integer limit,Integer requested,Throwable cause){super("Groq rechazó la solicitud por exceder el presupuesto ITPM"+(limit==null?"":"; límite="+limit)+(requested==null?"":"; solicitado="+requested)+".",cause);this.limit=limit;this.requested=requested;}
    }
    static final class ResponseTruncatedException extends RuntimeException {
        ResponseTruncatedException(int maximumTokens){super("El proveedor finalizó la respuesta al alcanzar el máximo de " + maximumTokens + " tokens de salida.");}
    }
    static final class OutputBudgetExceededException extends RuntimeException {
        final Integer limit,requested;
        OutputBudgetExceededException(Integer limit,Integer requested,Throwable cause){super("Groq rechazó la solicitud por exceder el presupuesto OTPM"+(limit==null?"":"; límite="+limit)+(requested==null?"":"; solicitado="+requested)+".",cause);this.limit=limit;this.requested=requested;}
    }
    static final class AccumulatedResultLimitException extends RuntimeException {
        final int actual,maximum;
        AccumulatedResultLimitException(int actual,int maximum){super("El resultado estructurado acumulado alcanzó el límite configurado de "+maximum+" caracteres (tamaño calculado: "+actual+").");this.actual=actual;this.maximum=maximum;}
    }
    static final class AccumulatedSourceTextLimitException extends RuntimeException {
        final int actual,maximum;
        AccumulatedSourceTextLimitException(int actual,int maximum){super("El texto temporal requerido para validar evidencias alcanzó el límite configurado de "+maximum+" caracteres (tamaño calculado: "+actual+").");this.actual=actual;this.maximum=maximum;}
    }

    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile(
            "(?i)((?:api[_-]?key|access[_-]?token|refresh[_-]?token|id[_-]?token|client[_-]?secret|password|authorization)\\s*[:=]\\s*)(?:bearer\\s+)?[^\\s,;]+"
    );
    private static final Pattern BEARER = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern GROQ_KEY = Pattern.compile("(?i)gsk_[A-Za-z0-9_-]{12,}");
    private static final Pattern URL = Pattern.compile("https?://[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROVIDER_MESSAGE = Pattern.compile("(?is)\\\"(?:message|error_description)\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\]){1,700})\\\"");

    public static Failure classify(Stage stage, Throwable error) {
        Stage resolvedStage = stage == null ? Stage.FINALIZACION : stage;
        Throwable root = rootCause(error);
        Integer http = httpStatus(error);
        String code;
        String user;
        String action;

        if(error instanceof QuotaDeferredException quota){
            code="AI_PROVIDER_QUOTA_WAIT";resolvedStage=Stage.SOLICITUD_PROVEEDOR;
            user=quota.waitKnown()?"El análisis quedó pausado hasta que se restablezca la cuota del proveedor de IA.":"El análisis quedó pausado porque el proveedor no informó un restablecimiento confiable de la cuota.";
            action=quota.waitKnown()?"Reanuda el análisis cuando termine la espera indicada; se conservaron los checkpoints.":"Consulta la disponibilidad de cuota del proveedor y reanuda manualmente; no se estimó un tiempo de restablecimiento.";
        } else if(error instanceof OutputBudgetExceededException budget){
            code="AI_OUTPUT_BUDGET_EXCEEDED";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user=resolvedStage==Stage.SELECCION_INICIAL?"El proveedor no dispone de presupuesto de salida para clasificar el lote.":"La respuesta solicitada supera el presupuesto de salida disponible del proveedor.";
            action=resolvedStage==Stage.SELECCION_INICIAL?"El lote fallido se puede reintentar sin repetir los lotes completados.":"El sistema reducirá el trabajo por fragmento; espera a que se guarde el avance antes de reintentar.";
        } else if(error instanceof InputBudgetExceededException budget){
            code="AI_INPUT_BUDGET_EXCEEDED";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.PREPARACION_SOLICITUD;
            user="El contenido de este fragmento supera el presupuesto de entrada disponible del proveedor.";
            action="El sistema dividirá el fragmento; el análisis se detendrá de forma recuperable si el límite persiste.";
        } else if(error instanceof RequestInputTokensExceededException){
            code="AI_INPUT_REQUEST_LIMIT_REACHED";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.PREPARACION_SOLICITUD;
            user="La solicitud supera el tamaño seguro configurado para el proveedor de IA.";
            action="El sistema reducirá el fragmento y conservará los checkpoints anteriores.";
        } else if(error instanceof AccumulatedResultLimitException){
            code="ANALYSIS_RESULT_LIMIT_REACHED";resolvedStage=Stage.CHECKPOINT;
            user="El análisis alcanzó el límite seguro del resultado acumulado y se detuvo conservando el avance anterior.";
            action="Reduce el tamaño de trabajo o revisa el límite técnico antes de reanudar; no se descartaron hallazgos ya guardados.";
        } else if(error instanceof AccumulatedSourceTextLimitException){
            code="ANALYSIS_SOURCE_TEXT_LIMIT_REACHED";resolvedStage=Stage.PREPARACION_SOLICITUD;
            user="La información documental temporal necesaria para validar evidencias superó el límite seguro.";
            action="El análisis se detuvo sin truncar la evidencia y conservó los checkpoints anteriores.";
        } else if(error instanceof RequestPayloadTooLargeException){
            code="AI_REQUEST_TOO_LARGE";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.PREPARACION_SOLICITUD;
            user="El conjunto documental es demasiado grande para una sola solicitud.";
            action="El sistema lo dividirá en fragmentos más pequeños y conservará el avance.";
        } else if(error instanceof ResponseTruncatedException){
            code="AI_RESPONSE_TRUNCATED";
            if(resolvedStage!=Stage.SELECCION_INICIAL)resolvedStage=Stage.VALIDACION_RESPUESTA;
            user=resolvedStage==Stage.SELECCION_INICIAL
                    ?"La respuesta de clasificación del catálogo quedó incompleta. No se aplicó ninguna clasificación de ese lote."
                    :"La respuesta de IA quedó incompleta para este grupo de documentos.";
            action=resolvedStage==Stage.SELECCION_INICIAL
                    ?"El sistema dividirá el lote de selección y reintentará sus sublotes; los lotes ya validados se conservarán."
                    :"El análisis intentará procesar el grupo en fragmentos menores.";
        } else if (error instanceof ResponseStatusException response
                && response.getStatusCode().value() == HttpStatus.SERVICE_UNAVAILABLE.value()
                && safeMessage(error).toLowerCase().contains("no está configurado")) {
            code = "AI_PROVIDER_NOT_CONFIGURED";
            resolvedStage = Stage.CONFIGURACION_PROVEEDOR;
            user = "El proveedor de IA no está configurado en el servidor.";
            action = "Solicita al administrador revisar la configuración del proveedor.";
        } else if (error instanceof java.util.concurrent.RejectedExecutionException) {
            code = "ANALYSIS_QUEUE_FULL";
            resolvedStage = Stage.FINALIZACION;
            user = "La cola de análisis está ocupada y no se pudo iniciar esta ejecución.";
            action = "Espera a que finalicen otros análisis e inténtalo nuevamente.";
        } else if (http != null && (http == 401 || http == 403)) {
            code = "AI_PROVIDER_AUTH_FAILED";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user = "El proveedor de IA rechazó la autenticación del servidor.";
            action = "Solicita al administrador verificar la credencial configurada, sin compartirla por este medio.";
        } else if (http != null && http == 429) {
            code = "AI_PROVIDER_RATE_LIMIT";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user = "El proveedor de IA alcanzó su límite de solicitudes.";
            action = "Espera antes de reintentar el análisis.";
        } else if(http!=null&&http==413){
            code="AI_PROVIDER_REQUEST_TOO_LARGE";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user="El proveedor rechazó el tamaño de una solicitud documental.";
            action="El sistema intentará dividir el contenido en grupos más pequeños.";
        } else if(root instanceof GroqAnalysisResponseValidator.ResponseValidationException validation){
            code="AI_RESPONSE_INVALID";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.VALIDACION_RESPUESTA;
            user=resolvedStage==Stage.SELECCION_INICIAL?"La respuesta de clasificación no cumplió el formato esperado; no se aplicó ninguna clasificación de ese lote.":"La respuesta de IA no cumplió el formato esperado. El documento no se incorporó al análisis y los avances anteriores se conservaron.";
            action=resolvedStage==Stage.SELECCION_INICIAL?"Corrige o reintenta el lote; las clasificaciones anteriores se conservaron.":"Revisa el detalle técnico de validación y vuelve a intentar el documento.";
        } else if ((root instanceof tools.jackson.core.JacksonException)
                && (resolvedStage == Stage.SOLICITUD_PROVEEDOR || resolvedStage == Stage.CONFIGURACION_PROVEEDOR || resolvedStage == Stage.SELECCION_INICIAL || resolvedStage == Stage.VALIDACION_RESPUESTA)) {
            code="AI_JSON_MALFORMED";resolvedStage=resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.VALIDACION_RESPUESTA;
            user=resolvedStage==Stage.SELECCION_INICIAL?"Groq respondió con una clasificación que no era JSON legible.":"El proveedor respondió, pero el contenido no era un JSON legible.";
            action=resolvedStage==Stage.SELECCION_INICIAL?"Reintenta el lote pendiente; los lotes completados se conservaron.":"Reintenta el documento; los hallazgos previos validados se conservaron.";
        } else if (root instanceof IllegalArgumentException && "empty AI response".equals(root.getMessage())
                && (resolvedStage == Stage.SOLICITUD_PROVEEDOR || resolvedStage == Stage.CONFIGURACION_PROVEEDOR || resolvedStage == Stage.SELECCION_INICIAL
                    || resolvedStage == Stage.VALIDACION_RESPUESTA)) {
            code = "AI_RESPONSE_EMPTY";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.VALIDACION_RESPUESTA;
            user = "El proveedor de IA respondió sin contenido utilizable.";
            action = "Revisa el estado del proveedor y vuelve a intentar el análisis.";
        } else if ((root instanceof tools.jackson.core.JacksonException || root instanceof IllegalArgumentException)
                && (resolvedStage == Stage.SOLICITUD_PROVEEDOR || resolvedStage == Stage.CONFIGURACION_PROVEEDOR || resolvedStage == Stage.SELECCION_INICIAL
                    || resolvedStage == Stage.VALIDACION_RESPUESTA)) {
            code = "AI_RESPONSE_INVALID";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.VALIDACION_RESPUESTA;
            user = "La respuesta del proveedor no cumple el formato esperado.";
            action = "Revisa los detalles técnicos saneados o reintenta el análisis.";
        } else if (http != null && (resolvedStage == Stage.SOLICITUD_PROVEEDOR || resolvedStage == Stage.CONFIGURACION_PROVEEDOR)) {
            code = "AI_PROVIDER_HTTP_ERROR";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user = "El proveedor de IA rechazó la solicitud.";
            action = "Revisa el código HTTP y la configuración del modelo antes de reintentar.";
        } else if (isTimeout(error)) {
            code = "AI_PROVIDER_TIMEOUT";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user = "El proveedor de IA no respondió dentro del tiempo esperado.";
            action = "Puedes reintentar el análisis más tarde.";
        } else if (error instanceof ResourceAccessException || root instanceof java.io.IOException) {
            code = "AI_PROVIDER_CONNECTION_FAILED";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.SOLICITUD_PROVEEDOR;
            user = "No fue posible establecer comunicación con el proveedor de IA.";
            action = "Comprueba la conectividad del servidor y vuelve a intentarlo.";
        } else if (resolvedStage == Stage.REGISTRO_INTERACCION) {
            code = "ANALYSIS_INTERACTION_LOG_FAILED";
            user = "No fue posible registrar de forma segura la solicitud de análisis.";
            action = "Informa al equipo técnico antes de volver a intentarlo.";
        } else if (resolvedStage == Stage.SELECCION_INICIAL) {
            code="AI_SELECTION_FAILED";user="No se pudo completar la clasificación inicial de los documentos.";
            action="Reintenta esta ejecución; las clasificaciones de lotes completados se conservaron.";
        } else if (resolvedStage == Stage.VALIDACION_RESPUESTA
                || error instanceof tools.jackson.core.JacksonException
                || error instanceof IllegalArgumentException && resolvedStage == Stage.SOLICITUD_PROVEEDOR) {
            code = "AI_RESPONSE_INVALID";
            resolvedStage = resolvedStage==Stage.SELECCION_INICIAL?Stage.SELECCION_INICIAL:Stage.VALIDACION_RESPUESTA;
            user = "La respuesta del proveedor no cumple el formato esperado.";
            action = "Revisa los detalles técnicos saneados o reintenta el análisis.";
        } else if (resolvedStage == Stage.CONSTRUCCION_CONTEXTO || resolvedStage == Stage.PLANIFICACION_FRAGMENTOS) {
            code = "ANALYSIS_CONTEXT_INVALID";
            user = "No fue posible preparar el contexto documental para el análisis.";
            action = "Verifica que las extracciones vigentes estén completas y vuelve a intentarlo.";
        } else if (resolvedStage == Stage.CHECKPOINT) {
            code = "ANALYSIS_CHECKPOINT_FAILED";
            user = "No fue posible guardar el avance recuperable del análisis.";
            action = "Conserva el identificador de la ejecución e informa al equipo técnico.";
        } else if (resolvedStage == Stage.PERSISTENCIA || error instanceof DataAccessException) {
            code = "ANALYSIS_PERSISTENCE_FAILED";
            resolvedStage = Stage.PERSISTENCIA;
            user = "No fue posible guardar los resultados del análisis.";
            action = "Conserva el identificador de la ejecución e informa al equipo técnico.";
        } else if (resolvedStage == Stage.CONSOLIDACION) {
            code = "ANALYSIS_CONSOLIDATION_FAILED";
            user = "No fue posible consolidar las propuestas del análisis.";
            action = "Revisa el diagnóstico y reintenta cuando corresponda.";
        } else if (resolvedStage == Stage.VALIDACION_DOCUMENTO) {
            code = "ANALYSIS_DOCUMENT_INVALID";
            user = "Un documento no pudo validarse para esta ejecución.";
            action = "Comprueba que siga presente en la sincronización vigente y vuelve a actualizar el expediente.";
        } else if (resolvedStage == Stage.PREPARACION_SOLICITUD) {
            code = "AI_REQUEST_PREPARATION_FAILED";
            user = "No fue posible preparar la solicitud para el proveedor de IA.";
            action = "Revisa la configuración técnica del análisis e inténtalo nuevamente.";
        } else if (resolvedStage == Stage.FINALIZACION) {
            code = "ANALYSIS_FINALIZATION_FAILED";
            user = "El análisis terminó, pero no se pudo cerrar correctamente su estado.";
            action = "Conserva el identificador de la ejecución e informa al equipo técnico.";
        } else if (resolvedStage == Stage.LECTURA_EXTRACCION || resolvedStage == Stage.RECUPERACION_DOCUMENTOS) {
            code = "ANALYSIS_DOCUMENT_UNAVAILABLE";
            user = "No fue posible recuperar una extracción vigente para el análisis.";
            action = "Revisa el estado de extracción del documento y actualiza la carpeta si corresponde.";
        } else {
            code = "ANALYSIS_UNEXPECTED_ERROR";
            user = "El análisis terminó con un error inesperado.";
            action = "Conserva el identificador de la ejecución e informa al equipo técnico.";
        }

        return new Failure(code, resolvedStage, user, action,
                error == null ? "UnknownException" : error.getClass().getSimpleName(),
                root == null || root == error ? null : root.getClass().getSimpleName(),
                technicalDetail(error, resolvedStage, http), http);
    }

    static Failure documentFailure(Throwable error){
        Throwable original=error;
        for(Throwable item:chain(error))if(item instanceof RestClientResponseException){original=item;break;}
        for(Throwable item:chain(error))if(item instanceof OutputBudgetExceededException)return classify(Stage.SOLICITUD_PROVEEDOR,item);
        Failure detail=classify(Stage.VALIDACION_RESPUESTA,original);
        return new Failure("AI_DOCUMENT_ANALYSIS_FAILED",Stage.VALIDACION_RESPUESTA,
                "No se pudo obtener una respuesta utilizable para este grupo de fragmentos; los otros documentos se procesaron por separado.",
                "Verifica la extracción de este documento y vuelve a analizarlo en una nueva ejecución.",
                detail.exceptionType(),detail.rootCauseType(),detail.technicalDetail(),detail.httpStatus());
    }

    private static String technicalDetail(Throwable error, Stage stage, Integer http) {
        if (error == null) return "No se recibió información de excepción.";
        Throwable root=rootCause(error);
        if(root instanceof GroqAnalysisResponseValidator.ResponseValidationException validation)
            return validation.path()+": formato incompatible ("+validation.code()+").";
        if(root instanceof tools.jackson.core.JacksonException)return "JSON recibido no se pudo parsear; contenido omitido.";
        if(error instanceof RequestPayloadTooLargeException||error instanceof RequestInputTokensExceededException||error instanceof InputBudgetExceededException
                ||error instanceof ResponseTruncatedException||error instanceof OutputBudgetExceededException||error instanceof AccumulatedResultLimitException
                ||error instanceof AccumulatedSourceTextLimitException)return safeMessage(error);
        if (error instanceof RestClientResponseException response) {
            String providerMessage = providerMessage(response.getResponseBodyAsString());
            return providerMessage == null ? "El proveedor devolvió una respuesta HTTP no exitosa."
                    : "El proveedor devolvió HTTP " + response.getStatusCode().value() + ": " + providerMessage;
        }
        if (error instanceof DataAccessException) return "Se produjo un error de acceso a persistencia; se omite el detalle SQL por seguridad.";
        if (error instanceof tools.jackson.core.JacksonException) return "No se pudo interpretar la estructura JSON; se omite el contenido recibido.";
        String message = safeMessage(error);
        if (message.isBlank()) return "Excepción durante la etapa " + stage.name() + ".";
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }

    private static String safeMessage(Throwable error) {
        if (error == null || error.getMessage() == null) return "";
        String safe = error.getMessage().replaceAll("[\\r\\n\\t]+", " ");
        safe = SECRET_ASSIGNMENT.matcher(safe).replaceAll("$1[REDACTADO]");
        safe = BEARER.matcher(safe).replaceAll("Bearer [REDACTADO]");
        safe = GROQ_KEY.matcher(safe).replaceAll("[CREDENCIAL REDACTADA]");
        safe = URL.matcher(safe).replaceAll("[URL OMITIDA]");
        return safe;
    }

    private static String providerMessage(String body) {
        if (body == null || body.isBlank()) return null;
        var matcher = PROVIDER_MESSAGE.matcher(body);
        if (!matcher.find()) return null;
        String value = matcher.group(1).replace("\\\\n", " ").replace("\\\\r", " ")
                .replace("\\\\t", " ").replace("\\\\\"", "\\\"");
        value = sanitize(value);
        return value.isBlank() ? null : value.substring(0, Math.min(value.length(), 500));
    }

    static String sanitizedDiagnostic(Throwable error) {
        return error == null ? "" : sanitize(error.getMessage());
    }

    private static String sanitize(String input) {
        if (input == null) return "";
        String safe = input.replaceAll("[\\r\\n\\t]+", " ");
        safe = SECRET_ASSIGNMENT.matcher(safe).replaceAll("$1[REDACTADO]");
        safe = BEARER.matcher(safe).replaceAll("Bearer [REDACTADO]");
        safe = GROQ_KEY.matcher(safe).replaceAll("[CREDENCIAL REDACTADA]");
        safe = URL.matcher(safe).replaceAll("[URL OMITIDA]");
        return safe.length() > 700 ? safe.substring(0, 700) : safe;
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable item : chain(error)) {
            if (item instanceof SocketTimeoutException || item instanceof HttpTimeoutException
                    || item instanceof java.util.concurrent.TimeoutException) return true;
        }
        return error instanceof ResourceAccessException && safeMessage(error).toLowerCase().contains("timed out");
    }

    private static Integer httpStatus(Throwable error) {
        for (Throwable item : chain(error)) {
            if (item instanceof RestClientResponseException response) return response.getStatusCode().value();
            if (item instanceof ResponseStatusException response) return response.getStatusCode().value();
        }
        return null;
    }

    private static Throwable rootCause(Throwable error) {
        Throwable current = error;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        while (current != null && current.getCause() != null && seen.add(current)) current = current.getCause();
        return current;
    }

    private static Iterable<Throwable> chain(Throwable error) {
        java.util.List<Throwable> result = new java.util.ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable current = error; current != null && seen.add(current); current = current.getCause()) result.add(current);
        return result;
    }
}
