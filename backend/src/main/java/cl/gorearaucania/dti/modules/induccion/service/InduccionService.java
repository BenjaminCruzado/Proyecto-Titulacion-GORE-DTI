package cl.gorearaucania.dti.modules.induccion.service;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.*;
import cl.gorearaucania.dti.modules.induccion.repository.InduccionRepository;
import cl.gorearaucania.dti.modules.induccion.repository.InduccionRepository.FichaAsociadaBase;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InduccionService {
    private final InduccionRepository repository;

    public InduccionService(InduccionRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public List<CategoriaDto> categorias(boolean soloPublicadas) { return repository.categorias(soloPublicadas); }

    @Transactional
    public CategoriaCreadaDto crearCategoria(String value) {
        String name = normalizeCategory(value);
        CategoriaDto created = repository.insertarCategoriaSiNoExiste(name);
        if (created != null) return new CategoriaCreadaDto(created, true);
        CategoriaDto existing = repository.findCategoriaNormalizada(name);
        if (existing != null) return new CategoriaCreadaDto(existing, false);
        throw new ResponseStatusException(HttpStatus.CONFLICT, "No fue posible crear la categoría con ese nombre.");
    }

    @Transactional
    public CategoriaDto renombrarCategoria(int id, String value) {
        String name = normalizeCategory(value);
        if (repository.bloquearCategoria(id) == null) throw notFound("Categoría no encontrada.");
        try {
            CategoriaDto renamed = repository.renombrarCategoria(id, name);
            if (renamed == null) throw notFound("Categoría no encontrada.");
            return renamed;
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una categoría con ese nombre.");
        }
    }

    @Transactional(readOnly = true)
    public CategoriaEliminacionPreviewDto vistaPreviaEliminacionCategoria(int id) {
        CategoriaDto category = repository.findCategoria(id);
        if (category == null) throw notFound("Categoría no encontrada.");
        return preview(category, repository.fichasAsociadas(id));
    }

    @Transactional
    public CategoriaEliminadaDto eliminarCategoriaVacia(int id) {
        CategoriaDto category = repository.bloquearCategoria(id);
        if (category == null) throw notFound("Categoría no encontrada.");
        List<FichaAsociadaBase> fichas = repository.bloquearFichasAsociadas(id);
        repository.bloquearAsociacionesDeFichas(fichas.stream().map(FichaAsociadaBase::idFicha).toList());
        if (!fichas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La categoría tiene fichas asociadas; revise la vista previa antes de eliminarla.");
        }
        if (repository.eliminarCategoriaVacia(id) != 1) throw notFound("Categoría no encontrada.");
        return new CategoriaEliminadaDto(id, category.nombreCategoria(), 0);
    }

    @Transactional
    public CategoriaEliminadaDto eliminarCategoria(int id, String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "La confirmación requiere la revisión de la vista previa.");
        }
        CategoriaDto category = repository.bloquearCategoria(id);
        if (category == null) throw notFound("Categoría no encontrada.");
        List<FichaAsociadaBase> lockedFichas = repository.bloquearFichasAsociadas(id);
        List<Integer> fichaIds = lockedFichas.stream().map(FichaAsociadaBase::idFicha).toList();
        repository.bloquearAsociacionesDeFichas(fichaIds);
        CategoriaEliminacionPreviewDto current = preview(category, lockedFichas);
        String expected = ifMatch.replace("\"", "").trim();
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), current.revision().getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED,
                    "Las fichas o categorías asociadas cambiaron. Actualice la revisión antes de confirmar.");
        }
        repository.marcarFichasModificadas(fichaIds);
        int deletedLinks = repository.borrarAsociacionesCategoria(id);
        if (deletedLinks != fichaIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Las asociaciones cambiaron durante la eliminación; no se aplicaron cambios.");
        }
        if (repository.eliminarCategoriaVacia(id) != 1) throw notFound("Categoría no encontrada.");
        return new CategoriaEliminadaDto(id, category.nombreCategoria(), deletedLinks);
    }

    @Transactional(readOnly = true)
    public PaginaFichasDto listarFichas(String q, Integer categoriaId, boolean sinCategoria,
                                       String estado, boolean administrador, int page, int size) {
        validatePage(page, size);
        if (q != null && q.length() > 200) throw badRequest("El texto de búsqueda excede 200 caracteres.");
        if (categoriaId != null && sinCategoria) throw badRequest("Seleccione una categoría o 'Sin categoría', no ambos.");
        String effectiveState = administrador ? estado : "Publicado";
        validateState(effectiveState, true);
        if (categoriaId != null && repository.findCategoria(categoriaId) == null) throw notFound("Categoría no encontrada.");
        List<FichaDto> rows = repository.fichas(q, categoriaId, sinCategoria, effectiveState, page, size);
        long total = repository.contarFichas(q, categoriaId, sinCategoria, effectiveState);
        return new PaginaFichasDto(rows, page, size, total, (int) Math.ceil((double) total / size));
    }

    @Transactional(readOnly = true)
    public FichaDto obtenerFicha(int id, boolean administrador) {
        FichaDto ficha = repository.ficha(id);
        if (ficha == null || (!administrador && !"Publicado".equals(ficha.estadoFicha()))) throw notFound("Ficha no encontrada.");
        return ficha;
    }

    @Transactional
    public FichaDto crearFicha(CrearFichaRequest request, int creatorId) {
        validateUrl(request.urlManualExterno()); validateState(request.estadoFicha(), false);
        List<Integer> ids = uniqueCategoryIds(request.categoriaIds());
        bloquearCategoriasExistentes(ids);
        FichaDto ficha = repository.insertarFicha(request.titulo().strip(), request.bajadaResumen().strip(),
                normalizeUrl(request.urlManualExterno()), request.estadoFicha(), creatorId);
        repository.insertarAsociaciones(ficha.idFicha(), ids);
        return repository.ficha(ficha.idFicha());
    }

    @Transactional
    public FichaDto editarFicha(int id, EditarFichaRequest request) {
        validateUrl(request.urlManualExterno()); validateState(request.estadoFicha(), false);
        List<Integer> requested = uniqueCategoryIds(request.categoriaIds());
        List<Integer> before = repository.categoriasDeFicha(id);
        Set<Integer> locks = new LinkedHashSet<>(before); locks.addAll(requested);
        bloquearCategoriasExistentes(locks);
        if (repository.bloquearFicha(id) == null) throw notFound("Ficha no encontrada.");
        repository.actualizarFicha(id, request.titulo().strip(), request.bajadaResumen().strip(),
                normalizeUrl(request.urlManualExterno()), request.estadoFicha());
        if (!new LinkedHashSet<>(before).equals(new LinkedHashSet<>(requested))) repository.reemplazarAsociaciones(id, requested);
        return repository.ficha(id);
    }

    @Transactional
    public FichaDto cambiarEstado(int id, String state) {
        validateState(state, false);
        List<Integer> categories = repository.categoriasDeFicha(id);
        repository.bloquearCategorias(categories);
        FichaDto before = repository.bloquearFicha(id);
        if (before == null) throw notFound("Ficha no encontrada.");
        repository.actualizarFicha(id, before.titulo(), before.bajadaResumen(), before.urlManualExterno(), state);
        return repository.ficha(id);
    }

    @Transactional
    public void eliminarFicha(int id) {
        if (repository.eliminarFicha(id) != 1) throw notFound("Ficha no encontrada.");
    }

    private CategoriaEliminacionPreviewDto preview(CategoriaDto category, List<FichaAsociadaBase> bases) {
        Map<Integer, List<CategoriaDto>> allCategories = repository.categoriasDe(bases.stream().map(FichaAsociadaBase::idFicha).toList());
        List<FichaAsociadaDto> fichas = bases.stream().map(base -> new FichaAsociadaDto(
                base.idFicha(), base.titulo(),
                allCategories.getOrDefault(base.idFicha(), List.of()).stream()
                        .filter(item -> item.idCategoriaInduccion() != category.idCategoriaInduccion()).toList(),
                base.fechaModificacion())).toList();
        return new CategoriaEliminacionPreviewDto(category, revision(category, fichas), fichas);
    }

    private String revision(CategoriaDto category, List<FichaAsociadaDto> fichas) {
        StringBuilder value = new StringBuilder();
        append(value, category.idCategoriaInduccion()); append(value, category.nombreCategoria());
        fichas.stream().sorted(java.util.Comparator.comparingInt(FichaAsociadaDto::idFicha)).forEach(ficha -> {
            append(value, ficha.idFicha()); append(value, ficha.titulo());
            append(value, ficha.fechaUltimaModificacion() == null ? "" : ficha.fechaUltimaModificacion().toString());
            ficha.categorias().stream().sorted(java.util.Comparator.comparingInt(CategoriaDto::idCategoriaInduccion)).forEach(cat -> {
                append(value, cat.idCategoriaInduccion()); append(value, cat.nombreCategoria());
            });
        });
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private void append(StringBuilder to, Object value) {
        String item = String.valueOf(value); to.append(item.length()).append(':').append(item).append(';');
    }

    private String normalizeCategory(String value) {
        if (value == null) throw badRequest("El nombre de categoría es obligatorio.");
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFC).replaceAll("(?U)\\s+", " ").strip();
        if (normalized.isBlank()) throw badRequest("El nombre de categoría es obligatorio.");
        if (normalized.length() > 100) throw badRequest("El nombre de categoría no puede superar 100 caracteres.");
        return normalized;
    }

    private List<Integer> uniqueCategoryIds(List<Integer> categoryIds) {
        if (categoryIds == null) throw badRequest("La lista de categorías es obligatoria; puede estar vacía.");
        if (categoryIds.stream().anyMatch(id -> id == null || id < 1)) throw badRequest("Hay un identificador de categoría inválido.");
        List<Integer> ids = categoryIds.stream().distinct().sorted().toList();
        if (ids.size() != categoryIds.size()) throw badRequest("No se puede seleccionar la misma categoría más de una vez.");
        return ids;
    }

    private void validateUrl(String value) {
        if (value == null || value.isBlank()) return;
        try {
            URI uri = new URI(value.strip());
            String scheme = uri.getScheme();
            if (!uri.isAbsolute() || scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || uri.getUserInfo() != null) throw badRequest("La URL debe ser absoluta y usar HTTP o HTTPS.");
        } catch (URISyntaxException ex) { throw badRequest("La URL no tiene un formato válido."); }
    }

    private String normalizeUrl(String value) { return value == null || value.isBlank() ? null : value.strip(); }

    private void validateState(String state, boolean optional) {
        if (optional && (state == null || state.isBlank())) return;
        if (!"Borrador".equals(state) && !"Publicado".equals(state)) throw badRequest("Estado de ficha inválido.");
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw badRequest("Paginación inválida.");
    }

    private ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private ResponseStatusException notFound(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }

    private void bloquearCategoriasExistentes(java.util.Collection<Integer> ids) {
        try {
            repository.bloquearCategorias(ids);
        } catch (InduccionRepository.MissingCategoryException ex) {
            throw badRequest("Una o más categorías indicadas no existen.");
        }
    }
}
