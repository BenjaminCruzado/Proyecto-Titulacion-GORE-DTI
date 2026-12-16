package cl.gorearaucania.dti.modules.activo.repository;

import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.*;
import java.time.LocalDate;
import java.util.List;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class ActivoRepository {
    private final ActivoJpaQuery jpa;
    public ActivoRepository(ActivoJpaQuery jpa) { this.jpa = jpa; }

    private static final String SELECT = """
            SELECT ai.id_activo, ai.identificador_visual, ai.id_tipo_equipo, te.nombre_tipo,
                   te.requiere_detalle_pc, ai.categoria_equipo::text AS categoria_equipo,
                   ai.marca, ai.modelo, ai.numero_serie, ai.estado_operativo::text AS estado_operativo,
                   ai.fecha_ingreso, ai.id_bodega, ub.nombre_bodega,
                   dc.id_procesador, cp.marca AS marca_procesador, cp.modelo_familia,
                   cp.modelo_especifico, dc.memoria_ram_gb, dc.almacenamiento_disco,
                   dc.sistema_operativo, dc.version_so, dc.antivirus
            FROM public.activo_inventario ai
            JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
            LEFT JOIN public.ubicacion_bodega ub ON ub.id_bodega = ai.id_bodega
            LEFT JOIN public.detalle_computador dc ON dc.id_activo = ai.id_activo
            LEFT JOIN public.cat_procesador cp ON cp.id_procesador = dc.id_procesador
            """;
    private static final RowMapper<ActivoRow> MAPPER = (rs, n) -> new ActivoRow(
            rs.getInt("id_activo"), rs.getString("identificador_visual"), rs.getInt("id_tipo_equipo"),
            rs.getString("nombre_tipo"), rs.getBoolean("requiere_detalle_pc"), rs.getString("categoria_equipo"),
            rs.getString("marca"), rs.getString("modelo"), rs.getString("numero_serie"),
            rs.getString("estado_operativo"), rs.getObject("fecha_ingreso", LocalDate.class),
            (Integer) rs.getObject("id_bodega"), rs.getString("nombre_bodega"),
            (Integer) rs.getObject("id_procesador"), rs.getString("marca_procesador"),
            rs.getString("modelo_familia"), rs.getString("modelo_especifico"),
            (Integer) rs.getObject("memoria_ram_gb"), (Integer) rs.getObject("almacenamiento_disco"),
            rs.getString("sistema_operativo"), rs.getString("version_so"), rs.getString("antivirus"));

    public ActivoRow bloquear(int id) {
        List<ActivoRow> rows = jpa.query(SELECT + " WHERE ai.id_activo = ? FOR UPDATE OF ai", MAPPER, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }
    public ActivoRow obtener(int id) {
        List<ActivoRow> rows = jpa.query(SELECT + " WHERE ai.id_activo = ?", MAPPER, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }
    public List<ActivoRow> listarStock(String q, Integer tipoId, String categoria, int limit, long offset) {
        StringBuilder where = new StringBuilder(stockWhere());
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (tipoId != null) { where.append(" AND ai.id_tipo_equipo = ?"); args.add(tipoId); }
        if (categoria != null && !categoria.isBlank()) { where.append(" AND ai.categoria_equipo::text = ?"); args.add(categoria); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (CONCAT_WS(' ', ai.id_activo::text, ai.identificador_visual, ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo) ILIKE ? " +
                    "OR EXISTS (SELECT 1 FROM public.detalle_computador dc JOIN public.cat_procesador cp ON cp.id_procesador=dc.id_procesador WHERE dc.id_activo=ai.id_activo AND CONCAT_WS(' ', cp.marca, cp.modelo_familia, cp.modelo_especifico, dc.memoria_ram_gb::text, dc.almacenamiento_disco::text, dc.sistema_operativo, dc.version_so, dc.antivirus) ILIKE ?) " +
                    "OR EXISTS (SELECT 1 FROM public.interfaz_red ir WHERE ir.id_activo=ai.id_activo AND CONCAT_WS(' ', ir.tipo_interfaz::text, ir.direccion_mac::text, ir.direccion_ip::text) ILIKE ?))");
            String pattern="%"+q.trim()+"%"; args.add(pattern);args.add(pattern);args.add(pattern);
        }
        args.add(limit); args.add(offset);
        return jpa.query(SELECT + where + " ORDER BY ai.id_activo DESC LIMIT ? OFFSET ?", MAPPER, args.toArray());
    }
    public long contarStock(String q, Integer tipoId, String categoria) {
        StringBuilder where = new StringBuilder(stockWhere());
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (tipoId != null) { where.append(" AND ai.id_tipo_equipo = ?"); args.add(tipoId); }
        if (categoria != null && !categoria.isBlank()) { where.append(" AND ai.categoria_equipo::text = ?"); args.add(categoria); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (CONCAT_WS(' ', ai.id_activo::text, ai.identificador_visual, ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo) ILIKE ? " +
                    "OR EXISTS (SELECT 1 FROM public.detalle_computador dc JOIN public.cat_procesador cp ON cp.id_procesador=dc.id_procesador WHERE dc.id_activo=ai.id_activo AND CONCAT_WS(' ', cp.marca, cp.modelo_familia, cp.modelo_especifico, dc.memoria_ram_gb::text, dc.almacenamiento_disco::text, dc.sistema_operativo, dc.version_so, dc.antivirus) ILIKE ?) " +
                    "OR EXISTS (SELECT 1 FROM public.interfaz_red ir WHERE ir.id_activo=ai.id_activo AND CONCAT_WS(' ', ir.tipo_interfaz::text, ir.direccion_mac::text, ir.direccion_ip::text) ILIKE ?))");
            String pattern="%"+q.trim()+"%"; args.add(pattern);args.add(pattern);args.add(pattern);
        }
        Long n = jpa.queryForObject("SELECT COUNT(*) FROM public.activo_inventario ai JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo " + where, Long.class, args.toArray());
        return n == null ? 0 : n;
    }
    public long stockTotal() {
        Long n = jpa.queryForObject("SELECT COUNT(*) FROM public.activo_inventario ai " + stockWhere(), Long.class);
        return n == null ? 0 : n;
    }
    public List<ConteoCategoriaStockDto> contarStockPorCategoria() {
        return jpa.query("SELECT ai.categoria_equipo::text AS categoria, COUNT(*) AS cantidad FROM public.activo_inventario ai " + stockWhere() + " GROUP BY ai.categoria_equipo ORDER BY ai.categoria_equipo::text",
                (rs,n) -> new ConteoCategoriaStockDto(rs.getString("categoria"), rs.getLong("cantidad")));
    }
    public List<ConteoTipoDto> contarStockPorTipo() {
        return jpa.query("SELECT te.nombre_tipo, COUNT(*) cantidad FROM public.activo_inventario ai JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo " + stockWhere() + " GROUP BY te.id_tipo_equipo, te.nombre_tipo ORDER BY cantidad DESC, te.nombre_tipo",
                (rs,n) -> new ConteoTipoDto(rs.getString(1), rs.getLong(2)));
    }
    public List<ConteoMarcaStockDto> contarStockPorMarca() {
        return jpa.query("SELECT MIN(BTRIM(ai.marca)) AS marca, COUNT(*) AS cantidad FROM public.activo_inventario ai " + stockWhere() + " AND NULLIF(BTRIM(ai.marca), '') IS NOT NULL GROUP BY LOWER(BTRIM(ai.marca)) ORDER BY cantidad DESC, marca",
                (rs,n) -> new ConteoMarcaStockDto(rs.getString("marca"), rs.getLong("cantidad")));
    }
    private static String stockWhere() {
        return " WHERE ai.estado_operativo='Disponible'::public.activo_estado_operativo AND ai.id_bodega IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM public.asignacion_activo aa WHERE aa.id_activo=ai.id_activo AND aa.estado_custodia='Vigente'::public.asignacion_estado_custodia)";
    }
    public List<TipoEquipoDto> tipos() { return jpa.query("SELECT id_tipo_equipo,nombre_tipo,requiere_detalle_pc,categoria_predeterminada::text FROM public.tipo_equipo ORDER BY nombre_tipo", (rs,n)->new TipoEquipoDto(rs.getInt(1),rs.getString(2),rs.getBoolean(3),rs.getString(4))); }
    public List<String> categorias() { return jpa.query("SELECT unnest(enum_range(NULL::public.activo_categoria_equipo))::text", (rs,n)->rs.getString(1)); }
    public List<ProcesadorDto> procesadores() { return jpa.query("SELECT id_procesador,marca,modelo_familia,modelo_especifico FROM public.cat_procesador ORDER BY marca,modelo_familia", (rs,n)->new ProcesadorDto(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString("modelo_especifico"))); }
    public List<String> interfacesCatalogo() { return jpa.query("SELECT unnest(enum_range(NULL::public.interfaz_tipo))::text",(rs,n)->rs.getString(1)); }
    public OpcionesActivoDto opciones() {
        return new OpcionesActivoDto(
                valores("SELECT MIN(BTRIM(marca)) FROM public.activo_inventario WHERE NULLIF(BTRIM(marca),'') IS NOT NULL GROUP BY LOWER(BTRIM(marca)) ORDER BY LOWER(BTRIM(marca))"),
                valores("SELECT MIN(BTRIM(modelo)) FROM public.activo_inventario WHERE NULLIF(BTRIM(modelo),'') IS NOT NULL GROUP BY LOWER(BTRIM(modelo)) ORDER BY LOWER(BTRIM(modelo))"),
                valores("SELECT memoria_ram_gb::text FROM public.detalle_computador WHERE memoria_ram_gb IS NOT NULL GROUP BY memoria_ram_gb ORDER BY memoria_ram_gb"),
                valores("SELECT almacenamiento_disco::text FROM public.detalle_computador WHERE almacenamiento_disco IS NOT NULL GROUP BY almacenamiento_disco ORDER BY almacenamiento_disco"),
                valores("SELECT MIN(BTRIM(sistema_operativo)) FROM public.detalle_computador WHERE NULLIF(BTRIM(sistema_operativo),'') IS NOT NULL GROUP BY LOWER(BTRIM(sistema_operativo)) ORDER BY LOWER(BTRIM(sistema_operativo))"),
                valores("SELECT MIN(BTRIM(version_so)) FROM public.detalle_computador WHERE NULLIF(BTRIM(version_so),'') IS NOT NULL GROUP BY LOWER(BTRIM(version_so)) ORDER BY LOWER(BTRIM(version_so))"),
                valores("SELECT MIN(BTRIM(antivirus)) FROM public.detalle_computador WHERE NULLIF(BTRIM(antivirus),'') IS NOT NULL GROUP BY LOWER(BTRIM(antivirus)) ORDER BY LOWER(BTRIM(antivirus))"));
    }
    private List<String> valores(String sql) { return jpa.query(sql, (rs,n) -> rs.getString(1)); }
    public TipoEquipoDto crearTipo(String nombre, boolean requiereDetallePc, String categoriaPredeterminada) {
        return jpa.queryForObject("INSERT INTO public.tipo_equipo(nombre_tipo,requiere_detalle_pc,categoria_predeterminada) VALUES (?,?,CAST(? AS public.activo_categoria_equipo)) RETURNING id_tipo_equipo,nombre_tipo,requiere_detalle_pc,categoria_predeterminada::text",
                (rs,n)->new TipoEquipoDto(rs.getInt(1),rs.getString(2),rs.getBoolean(3),rs.getString(4)), nombre.trim(), requiereDetallePc, categoriaPredeterminada);
    }
    public boolean existeFamiliaProcesadorIgnoreCase(String modeloFamilia) {
        Boolean existe=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM public.cat_procesador WHERE LOWER(BTRIM(modelo_familia))=LOWER(BTRIM(?)))",Boolean.class,modeloFamilia);
        return Boolean.TRUE.equals(existe);
    }
    public ProcesadorDto crearProcesador(String marca,String modeloFamilia,String modeloEspecifico) {
        return jpa.queryForObject("INSERT INTO public.cat_procesador(marca,modelo_familia,modelo_especifico) VALUES (?,?,?) RETURNING id_procesador,marca,modelo_familia,modelo_especifico",
                (rs,n)->new ProcesadorDto(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),marca.trim(),modeloFamilia.trim(),blankNull(modeloEspecifico));
    }
    public boolean existeTipoIgnoreCase(String nombre) {
        Boolean existe=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM public.tipo_equipo WHERE LOWER(BTRIM(nombre_tipo))=LOWER(BTRIM(?)))", Boolean.class, nombre);
        return Boolean.TRUE.equals(existe);
    }
    public String valorCanonico(String campo, String valor) {
        if(valor==null||valor.isBlank())return valor;
        String sql=switch(campo){
            case "marca" -> "SELECT MIN(BTRIM(marca)) FROM public.activo_inventario WHERE LOWER(BTRIM(marca))=LOWER(BTRIM(?))";
            case "modelo" -> "SELECT MIN(BTRIM(modelo)) FROM public.activo_inventario WHERE LOWER(BTRIM(modelo))=LOWER(BTRIM(?))";
            case "sistemaOperativo" -> "SELECT MIN(BTRIM(sistema_operativo)) FROM public.detalle_computador WHERE LOWER(BTRIM(sistema_operativo))=LOWER(BTRIM(?))";
            case "versionSo" -> "SELECT MIN(BTRIM(version_so)) FROM public.detalle_computador WHERE LOWER(BTRIM(version_so))=LOWER(BTRIM(?))";
            case "antivirus" -> "SELECT MIN(BTRIM(antivirus)) FROM public.detalle_computador WHERE LOWER(BTRIM(antivirus))=LOWER(BTRIM(?))";
            default -> throw new IllegalArgumentException("Campo de catálogo no permitido.");
        };
        String existing=jpa.queryForObject(sql,String.class,valor.trim());
        return existing==null?valor.trim():existing;
    }
    public boolean existeActivo(int id) {
        Boolean exists=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM public.activo_inventario WHERE id_activo=?)",Boolean.class,id);
        return Boolean.TRUE.equals(exists);
    }
    public String tipoComputador(int idActivo) {
        List<String> rows=jpa.query("SELECT te.nombre_tipo FROM public.activo_inventario ai JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo WHERE ai.id_activo=? AND te.requiere_detalle_pc",(rs,n)->rs.getString(1),idActivo);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public TipoEquipoDto tipo(int id) {
        List<TipoEquipoDto> rows=jpa.query("SELECT id_tipo_equipo,nombre_tipo,requiere_detalle_pc,categoria_predeterminada::text FROM public.tipo_equipo WHERE id_tipo_equipo=?",(rs,n)->new TipoEquipoDto(rs.getInt(1),rs.getString(2),rs.getBoolean(3),rs.getString(4)),id);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public boolean existeNumeroSerie(String marca, String serie, Integer exceptId) {
        Boolean b = exceptId == null
                ? jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM public.activo_inventario WHERE marca=? AND numero_serie=?)", Boolean.class, marca, serie)
                : jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM public.activo_inventario WHERE marca=? AND numero_serie=? AND id_activo<>?)", Boolean.class, marca, serie, exceptId);
        return Boolean.TRUE.equals(b);
    }
    public int asignacionesVigentes(int id) { Integer n=jpa.queryForObject("SELECT COUNT(*) FROM public.asignacion_activo WHERE id_activo=? AND estado_custodia='Vigente'::public.asignacion_estado_custodia",Integer.class,id); return n==null?0:n; }
    public void bloquearAsignaciones(int id) { jpa.query("SELECT id_asignacion FROM public.asignacion_activo WHERE id_activo=? AND estado_custodia='Vigente'::public.asignacion_estado_custodia ORDER BY id_asignacion FOR UPDATE",(rs,n)->rs.getInt(1),id); }
    public Integer funcionarioAsignadoVigente(int id) { List<Integer> rows=jpa.query("SELECT id_funcionario FROM public.asignacion_activo WHERE id_activo=? AND estado_custodia='Vigente'::public.asignacion_estado_custodia ORDER BY id_asignacion",(rs,n)->rs.getInt(1),id); return rows.isEmpty()?null:rows.getFirst(); }
    public Integer crear(ActivoRequest r) {
        return jpa.queryForObject("INSERT INTO public.activo_inventario(id_tipo_equipo,id_bodega,numero_serie,categoria_equipo,marca,modelo,estado_operativo,fecha_ingreso,identificador_visual) VALUES (?,NULL,?,CAST(? AS public.activo_categoria_equipo),?,?,'Disponible'::public.activo_estado_operativo,?,?) RETURNING id_activo",
                Integer.class,r.idTipoEquipo(),blankNull(r.numeroSerie()),r.categoriaEquipo(),r.marca().trim(),r.modelo().trim(),r.fechaIngreso(),blankNull(r.identificadorVisual()));
    }
    public void actualizar(int id, ActivoRequest r) {
        jpa.update("UPDATE public.activo_inventario SET id_tipo_equipo=?,categoria_equipo=CAST(? AS public.activo_categoria_equipo),marca=?,modelo=?,numero_serie=?,identificador_visual=?,fecha_ingreso=? WHERE id_activo=?",
                r.idTipoEquipo(),r.categoriaEquipo(),r.marca().trim(),r.modelo().trim(),blankNull(r.numeroSerie()),blankNull(r.identificadorVisual()),r.fechaIngreso(),id);
    }
    public void actualizarClasificacion(int id,int tipo,String categoria) { jpa.update("UPDATE public.activo_inventario SET id_tipo_equipo=?,categoria_equipo=CAST(? AS public.activo_categoria_equipo) WHERE id_activo=?",tipo,categoria,id); }
    public void guardarDetalle(int id, DetalleRequest d) {
        if(d==null) return;
        jpa.update("INSERT INTO public.detalle_computador(id_activo,id_procesador,memoria_ram_gb,almacenamiento_disco,sistema_operativo,version_so,antivirus) VALUES (?,?,?,?,?,?,?) ON CONFLICT(id_activo) DO UPDATE SET id_procesador=EXCLUDED.id_procesador,memoria_ram_gb=EXCLUDED.memoria_ram_gb,almacenamiento_disco=EXCLUDED.almacenamiento_disco,sistema_operativo=EXCLUDED.sistema_operativo,version_so=EXCLUDED.version_so,antivirus=EXCLUDED.antivirus",id,d.idProcesador(),d.memoriaRamGb(),d.almacenamientoDisco(),blankNull(d.sistemaOperativo()),blankNull(d.versionSo()),blankNull(d.antivirus()));
    }
    public void eliminarDetalle(int id) { jpa.update("DELETE FROM public.detalle_computador WHERE id_activo=?",id); }
    public List<InterfazDto> interfaces(int id) { return jpa.query("SELECT id_interfaz,tipo_interfaz::text,direccion_mac::text,direccion_ip::text FROM public.interfaz_red WHERE id_activo=? ORDER BY id_interfaz",(rs,n)->new InterfazDto(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),id); }
    public void reemplazarInterfaces(int id,List<InterfazRequest> rows) {
        List<Integer> existentes=jpa.query("SELECT id_interfaz FROM public.interfaz_red WHERE id_activo=? ORDER BY id_interfaz FOR UPDATE",(rs,n)->rs.getInt(1),id);
        java.util.Set<Integer> solicitados=new java.util.HashSet<>();
        for(InterfazRequest r:rows) {
            String mac=blankNull(r.direccionMac());
            if(r.idInterfaz()!=null) {
                if(!existentes.contains(r.idInterfaz()) || !solicitados.add(r.idInterfaz())) throw new IllegalArgumentException("La interfaz indicada no pertenece al activo o está repetida.");
                jpa.update("UPDATE public.interfaz_red SET tipo_interfaz=CAST(? AS public.interfaz_tipo),direccion_mac=CAST(? AS macaddr),direccion_ip=CAST(? AS inet) WHERE id_interfaz=? AND id_activo=?",r.tipoInterfaz(),mac,blankNull(r.direccionIp()),r.idInterfaz(),id);
            } else jpa.update("INSERT INTO public.interfaz_red(id_activo,tipo_interfaz,direccion_mac,direccion_ip) VALUES (?,CAST(? AS public.interfaz_tipo),CAST(? AS macaddr),CAST(? AS inet))",id,r.tipoInterfaz(),mac,blankNull(r.direccionIp()));
        }
        for(Integer existing:existentes) if(!solicitados.contains(existing)) jpa.update("DELETE FROM public.interfaz_red WHERE id_interfaz=? AND id_activo=?",existing,id);
    }
    public void registrarHistorial(int id,int actor,String observacion) {
        jpa.update("INSERT INTO public.historial_activo(id_activo,id_funcionario_ti_registro,tipo_movimiento,observacion) VALUES (?,?,'Modificacion_Activo'::public.activo_tipo_movimiento,?)",id,actor,observacion);
    }
    public void registrarHistorial(int id,int actor,Integer idBodega,Integer idFuncionario,String observacion) {
        jpa.update("INSERT INTO public.historial_activo(id_activo,id_funcionario,id_funcionario_ti_registro,id_bodega,tipo_movimiento,observacion) VALUES (?,?,?,?,'Modificacion_Activo'::public.activo_tipo_movimiento,?)",id,idFuncionario,actor,idBodega,observacion);
    }
    public void registrarInicial(int id,int actor) { jpa.update("INSERT INTO public.historial_activo(id_activo,id_funcionario_ti_registro,tipo_movimiento,observacion) VALUES (?,?,'Registro_Inicial'::public.activo_tipo_movimiento,'Alta de activo desde RF-ACT-02')",id,actor); }
    public boolean requiereTipoDetalle(int tipo) { TipoEquipoDto t=tipo(tipo); return t!=null&&t.requiereDetallePc(); }
    private static String blankNull(String value) { return value==null||value.isBlank()?null:value.trim(); }

    public record ActivoRow(Integer id,String identificadorVisual,Integer tipoId,String tipo,boolean requiere,
            String categoria,String marca,String modelo,String serie,String estado,LocalDate fecha,Integer bodega,
            String nombreBodega,Integer procesadorId,String procesadorMarca,String procesadorFamilia,
            String procesadorEspecifico,Integer ram,Integer disco,String so,String version,String antivirus) {}
}
