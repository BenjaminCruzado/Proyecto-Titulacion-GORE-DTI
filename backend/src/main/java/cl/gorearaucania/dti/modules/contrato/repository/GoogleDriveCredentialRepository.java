package cl.gorearaucania.dti.modules.contrato.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class GoogleDriveCredentialRepository {
    private final JpaNativeQueryExecutor jpa;
    public GoogleDriveCredentialRepository(JpaNativeQueryExecutor jpa) { this.jpa = jpa; }

    public Optional<Credential> find(Integer employeeId) {
        List<Credential> rows = jpa.query("SELECT correo_google,refresh_token_cifrado,scopes,estado,version_clave,fecha_conexion,fecha_actualizacion FROM public.google_drive_credencial WHERE id_funcionario=?",
                (row, n) -> new Credential(row.getString(1), row.getBytes(2), row.getString(3), row.getString(4), row.getString(5),
                        row.getObject(6, OffsetDateTime.class), row.getObject(7, OffsetDateTime.class)), employeeId);
        return rows.stream().findFirst();
    }

    public void save(Integer employeeId, String email, byte[] encryptedToken, String scopes) {
        jpa.update("""
                INSERT INTO public.google_drive_credencial(id_funcionario,correo_google,refresh_token_cifrado,scopes)
                VALUES (?,?,?,?)
                ON CONFLICT (id_funcionario) DO UPDATE SET correo_google=EXCLUDED.correo_google,
                  refresh_token_cifrado=CASE WHEN octet_length(EXCLUDED.refresh_token_cifrado)>0
                    THEN EXCLUDED.refresh_token_cifrado ELSE google_drive_credencial.refresh_token_cifrado END,
                  scopes=EXCLUDED.scopes,estado='CONECTADO',fecha_actualizacion=CURRENT_TIMESTAMP
                """, employeeId, email, encryptedToken, scopes);
    }

    public void requireReconnect(Integer employeeId) {
        jpa.update("UPDATE public.google_drive_credencial SET estado='REQUIERE_RECONEXION',fecha_actualizacion=CURRENT_TIMESTAMP WHERE id_funcionario=?", employeeId);
    }

    public void delete(Integer employeeId) {
        jpa.update("DELETE FROM public.google_drive_credencial WHERE id_funcionario=?", employeeId);
    }

    public record Credential(String email, byte[] encryptedRefreshToken, String scopes, String status,
                             String keyVersion, OffsetDateTime connectedAt, OffsetDateTime updatedAt) {}
}
