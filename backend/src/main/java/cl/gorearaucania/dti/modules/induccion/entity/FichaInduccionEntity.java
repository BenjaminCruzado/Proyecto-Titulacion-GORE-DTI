package cl.gorearaucania.dti.modules.induccion.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ficha_induccion", schema = "public")
public class FichaInduccionEntity {
    public enum Estado { Borrador, Publicado }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ficha")
    private Integer idFicha;

    @Column(name = "titulo", nullable = false, length = 200)
    private String titulo;

    @Column(name = "bajada_resumen", nullable = false, columnDefinition = "text")
    private String bajadaResumen;

    @Column(name = "url_manual_externo", length = 500)
    private String urlManualExterno;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "estado_ficha", nullable = false, columnDefinition = "ficha_estado")
    private Estado estadoFicha;

    @Column(name = "id_funcionario_ti_creador", nullable = false)
    private Integer idFuncionarioTiCreador;

    @Column(name = "fecha_creacion", nullable = false)
    private OffsetDateTime fechaCreacion;

    @Column(name = "fecha_ultima_modificacion")
    private OffsetDateTime fechaUltimaModificacion;

    protected FichaInduccionEntity() {}

    public FichaInduccionEntity(String titulo, String bajadaResumen, String urlManualExterno,
                                Estado estadoFicha, Integer idFuncionarioTiCreador) {
        this.titulo = titulo;
        this.bajadaResumen = bajadaResumen;
        this.urlManualExterno = urlManualExterno;
        this.estadoFicha = estadoFicha;
        this.idFuncionarioTiCreador = idFuncionarioTiCreador;
    }

    @PrePersist
    void beforeInsert() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (fechaCreacion == null) fechaCreacion = now;
        fechaUltimaModificacion = now;
    }

    @PreUpdate
    void beforeUpdate() { fechaUltimaModificacion = OffsetDateTime.now(ZoneOffset.UTC); }

    public void actualizar(String titulo, String bajadaResumen, String urlManualExterno, Estado estadoFicha) {
        this.titulo = titulo;
        this.bajadaResumen = bajadaResumen;
        this.urlManualExterno = urlManualExterno;
        this.estadoFicha = estadoFicha;
        // Preserve the existing behavior: every accepted edit/publication refreshes this timestamp.
        this.fechaUltimaModificacion = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void marcarModificada() { this.fechaUltimaModificacion = OffsetDateTime.now(ZoneOffset.UTC); }

    public Integer getIdFicha() { return idFicha; }
    public String getTitulo() { return titulo; }
    public String getBajadaResumen() { return bajadaResumen; }
    public String getUrlManualExterno() { return urlManualExterno; }
    public Estado getEstadoFicha() { return estadoFicha; }
    public Integer getIdFuncionarioTiCreador() { return idFuncionarioTiCreador; }
    public OffsetDateTime getFechaCreacion() { return fechaCreacion; }
    public OffsetDateTime getFechaUltimaModificacion() { return fechaUltimaModificacion; }
}
