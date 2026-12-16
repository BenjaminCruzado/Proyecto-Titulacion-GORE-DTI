package cl.gorearaucania.dti.modules.activo.entity;

import jakarta.persistence.EnumeratedValue;

/** Java enum mappings for PostgreSQL enum labels as they exist in the Flyway schema. */
public final class ActivoEnums {
    private ActivoEnums() {}

    public enum Categoria {
        PRINCIPAL("Principal"), ACCESORIO("Accesorio");
        @EnumeratedValue private final String databaseValue;
        Categoria(String value) { this.databaseValue = value; }
    }

    public enum EstadoOperativo {
        DISPONIBLE("Disponible"), ASIGNADO("Asignado"), EN_BODEGA("En Bodega"),
        EN_MANTENCION("En Mantención"), DADO_DE_BAJA("Dado de Baja");
        @EnumeratedValue private final String databaseValue;
        EstadoOperativo(String value) { this.databaseValue = value; }
    }

    public enum TipoInterfaz {
        ETHERNET("Ethernet"), WIFI("Wi-Fi"), BLUETOOTH("Bluetooth");
        @EnumeratedValue private final String databaseValue;
        TipoInterfaz(String value) { this.databaseValue = value; }
    }

    public enum EstadoCustodia {
        VIGENTE("Vigente"), DEVUELTO("Devuelto"), PENDIENTE_CORRECCION("Pendiente_Correccion");
        @EnumeratedValue private final String databaseValue;
        EstadoCustodia(String value) { this.databaseValue = value; }
    }

    public enum EstadoCorreccion {
        PENDIENTE("Pendiente"), APROBADA("Aprobada"), RECHAZADA("Rechazada"), CANCELADA("Cancelada");
        @EnumeratedValue private final String databaseValue;
        EstadoCorreccion(String value) { this.databaseValue = value; }
    }

    public enum TipoMovimiento {
        INGRESO_BODEGA("Ingreso_Bodega"), TRASLADO_BODEGA("Traslado_Bodega"), ASIGNACION("Asignacion"),
        DEVOLUCION("Devolucion"), MANTENCION("Mantencion"), BAJA("Baja"), CORRECCION_ADMIN("Correccion_Admin"),
        REGISTRO_INICIAL("Registro_Inicial"), SALIDA_STOCK("Salida_Stock"), MODIFICACION_ACTIVO("Modificacion_Activo");
        @EnumeratedValue private final String databaseValue;
        TipoMovimiento(String value) { this.databaseValue = value; }
    }
}
