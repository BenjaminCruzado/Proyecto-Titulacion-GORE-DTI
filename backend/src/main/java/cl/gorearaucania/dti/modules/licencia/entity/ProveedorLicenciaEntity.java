package cl.gorearaucania.dti.modules.licencia.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "proveedor", schema = "public")
public class ProveedorLicenciaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_proveedor")
    private Integer idProveedor;

    @Column(name = "rut_proveedor", nullable = false, length = 30, unique = true)
    private String rutProveedor;

    @Column(name = "razon_social", nullable = false, length = 150)
    private String razonSocial;

    @Column(name = "contacto_email", length = 100)
    private String contactoEmail;

    protected ProveedorLicenciaEntity() {}

    public ProveedorLicenciaEntity(String rutProveedor, String razonSocial, String contactoEmail) {
        this.rutProveedor = rutProveedor;
        this.razonSocial = razonSocial;
        this.contactoEmail = contactoEmail;
    }

    public Integer getIdProveedor() { return idProveedor; }
    public String getRutProveedor() { return rutProveedor; }
    public String getRazonSocial() { return razonSocial; }
    public String getContactoEmail() { return contactoEmail; }
}
