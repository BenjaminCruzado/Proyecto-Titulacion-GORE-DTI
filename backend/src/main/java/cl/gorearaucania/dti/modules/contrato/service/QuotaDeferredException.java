package cl.gorearaucania.dti.modules.contrato.service;

import java.time.Instant;

/** Signals that the analysis must stop safely and wait for a quota window before manual resumption. */
public final class QuotaDeferredException extends RuntimeException {
    private final String dimension;
    private final Instant resumeAt;
    private final boolean waitKnown;
    public QuotaDeferredException(String dimension,Instant resumeAt,boolean waitKnown,Throwable cause){
        super("El análisis se pausó para proteger la cuota Groq"+(dimension==null?"":" ("+dimension+")")+".",cause);
        this.dimension=dimension;this.resumeAt=resumeAt;this.waitKnown=waitKnown;
    }
    public String dimension(){return dimension;}
    public Instant resumeAt(){return resumeAt;}
    public boolean waitKnown(){return waitKnown;}
}
