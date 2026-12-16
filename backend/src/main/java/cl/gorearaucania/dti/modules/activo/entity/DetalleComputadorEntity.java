package cl.gorearaucania.dti.modules.activo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "detalle_computador", schema = "public")
public class DetalleComputadorEntity {
    @Id @Column(name = "id_activo") private Integer idActivo;
    @MapsId @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_activo") private ActivoInventarioEntity activo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_procesador", nullable = false) private CatProcesadorEntity procesador;
    @Column(name = "memoria_ram_gb", nullable = false) private Integer memoriaRamGb;
    @Column(name = "almacenamiento_disco", nullable = false) private Integer almacenamientoDisco;
    @Column(name = "sistema_operativo", length = 50) private String sistemaOperativo;
    @Column(name = "version_so", length = 20) private String versionSo;
    @Column(name = "antivirus", length = 100) private String antivirus;
    protected DetalleComputadorEntity() {}
    public Integer getIdActivo() { return idActivo; }
    public CatProcesadorEntity getProcesador() { return procesador; }
}
