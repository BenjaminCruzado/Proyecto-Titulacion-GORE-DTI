package cl.gorearaucania.dti.modules.funcionario.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "funcionario")
public class FuncionarioEntity {
    public enum RolSistema { JefeDTI, PersonalDTI, Practicante }
    public enum VinculoInstitucional { PLANTA, CONTRATA, HONORARIOS, PRACTICANTE, OTRO }
    public enum EstadoOperativo { Activo, Pendiente, Desactivado }

    @Id
    @Column(name = "id_funcionario")
    private Integer idFuncionario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_unidad_org", nullable = false)
    private UnidadOrganizacionalEntity unidadOrganizacional;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_jefe_directo")
    private FuncionarioEntity jefeDirecto;

    @Column(name = "codigo_methasys")
    private Integer codigoMethasys;

    @Column(name = "rut", nullable = false)
    private String rut;

    @Column(name = "primer_nombre", nullable = false)
    private String primerNombre;

    @Column(name = "segundo_nombre")
    private String segundoNombre;

    @Column(name = "primer_apellido", nullable = false)
    private String primerApellido;

    @Column(name = "segundo_apellido")
    private String segundoApellido;

    @Column(name = "telefono_personal")
    private String telefonoPersonal;

    @Column(name = "correo_personal")
    private String correoPersonal;

    @Column(name = "correo_institucional", nullable = false)
    private String correoInstitucional;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "cargo", nullable = false)
    private String cargo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "rol_sistema", columnDefinition = "funcionario_rol_sistema")
    private RolSistema rolSistema;

    @Column(name = "piso_ubicacion")
    private String pisoUbicacion;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "vinculo_institucional", nullable = false, columnDefinition = "funcionario_vinculo")
    private VinculoInstitucional vinculoInstitucional;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "estado_operativo", nullable = false, columnDefinition = "funcionario_estado_operativo")
    private EstadoOperativo estadoOperativo;

    @Column(name = "fecha_ingreso")
    private LocalDate fechaIngreso;

    @Column(name = "fecha_creacion", nullable = false)
    private OffsetDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private OffsetDateTime fechaActualizacion;

    protected FuncionarioEntity() {}

    public Integer getIdFuncionario() { return idFuncionario; }
    public UnidadOrganizacionalEntity getUnidadOrganizacional() { return unidadOrganizacional; }
    public FuncionarioEntity getJefeDirecto() { return jefeDirecto; }
    public Integer getCodigoMethasys() { return codigoMethasys; }
    public String getRut() { return rut; }
    public String getPrimerNombre() { return primerNombre; }
    public String getSegundoNombre() { return segundoNombre; }
    public String getPrimerApellido() { return primerApellido; }
    public String getSegundoApellido() { return segundoApellido; }
    public String getTelefonoPersonal() { return telefonoPersonal; }
    public String getCorreoPersonal() { return correoPersonal; }
    public String getCorreoInstitucional() { return correoInstitucional; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getCargo() { return cargo; }
    public String getRolSistema() { return rolSistema == null ? null : rolSistema.name(); }
    public void setRolSistema(String rolSistema) { this.rolSistema = rolSistema == null ? null : RolSistema.valueOf(rolSistema); }
    public String getPisoUbicacion() { return pisoUbicacion; }
    public String getVinculoInstitucional() { return vinculoInstitucional == null ? null : vinculoInstitucional.name(); }
    public String getEstadoOperativo() { return estadoOperativo == null ? null : estadoOperativo.name(); }
    public LocalDate getFechaIngreso() { return fechaIngreso; }
}
