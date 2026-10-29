package com.agendaSa.usuarios.controller.v1;

import com.agendaSa.usuarios.dto.AtualizarUsuarioRequest;
import com.agendaSa.usuarios.dto.CriarUsuarioRequest;
import com.agendaSa.usuarios.dto.UsuarioPageResponse;
import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.service.UsuarioService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/usuarios")
public class UsuarioController {
    private static final Set<String> CAMPOS_ORDENACAO = Set.of(
            "id", "nome", "email", "perfil", "ativo", "criadoEm", "atualizadoEm");
    private final UsuarioService service;

    public UsuarioController(UsuarioService service) {

        this.service = service;
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> criar(@Valid @RequestBody CriarUsuarioRequest request) {
        UsuarioResponse usuario = service.criar(request);

        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(usuario.id()).toUri();
        return ResponseEntity.created(location).body(usuario);
    }

    @GetMapping
    public UsuarioPageResponse listar(@RequestParam(defaultValue = "0") @Min(0) int page,
                                      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                      @RequestParam(defaultValue = "id,asc") String sort) {
        String[] partes = sort.split(",", -1);
        if (partes.length != 2 || !CAMPOS_ORDENACAO.contains(partes[0])
                || !("asc".equalsIgnoreCase(partes[1]) || "desc".equalsIgnoreCase(partes[1]))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ordenação inválida; use campo,asc ou campo,desc");
        }
        Sort ordenacao = Sort.by(Sort.Direction.fromString(partes[1]), partes[0]);
        return UsuarioPageResponse.from(service.listar(PageRequest.of(page, size, ordenacao)));
    }

    @GetMapping("/{id}")
    public UsuarioResponse buscar(@PathVariable @Min(1) long id) {
        return service.buscar(id);
    }

    @PutMapping("/{id}")
    public UsuarioResponse atualizar(@PathVariable @Min(1) long id,
                                     @Valid @RequestBody AtualizarUsuarioRequest request) {
        return service.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativar(@PathVariable @Min(1) long id) {

        service.desativar(id);
    }
}
