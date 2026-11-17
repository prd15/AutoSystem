package br.com.autosystem.parceiro;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ParceiroRepository extends JpaRepository<Parceiro, Long> {

    // tipo e ativo nulos = sem filtro.
    @Query("""
            select p from Parceiro p
             where (:tipo is null or p.tipo = :tipo)
               and (:ativo is null or p.ativo = :ativo)
             order by lower(p.nome), p.id""")
    List<Parceiro> listar(@Param("tipo") TipoParceiro tipo, @Param("ativo") Boolean ativo);

    @Query("select p from Parceiro p where p.tipo = :tipo and lower(p.nome) = lower(:nome)")
    Optional<Parceiro> mesmoNome(@Param("tipo") TipoParceiro tipo, @Param("nome") String nome);

    Optional<Parceiro> findByCnpj(String cnpj);

    // O parceiro ja esta em algum contrato, cota ou grupo? JPQL sobre as outras entidades, sem o pacote
    // parceiro depender delas.
    default boolean emUso(Long id) {
        return bancoDeFinanciamento(id) || administradoraDeCota(id) || administradoraDeGrupo(id);
    }

    @Query("select count(f) > 0 from Financiamento f where f.banco.id = :id")
    boolean bancoDeFinanciamento(@Param("id") Long id);

    @Query("select count(c) > 0 from Consorcio c where c.administradora.id = :id")
    boolean administradoraDeCota(@Param("id") Long id);

    @Query("select count(g) > 0 from GrupoConsorcio g where g.administradora.id = :id")
    boolean administradoraDeGrupo(@Param("id") Long id);
}
