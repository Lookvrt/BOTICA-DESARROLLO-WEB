package com.example.boticadesarrolloweb.repository;

import com.example.boticadesarrolloweb.entity.CategoriaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoriaRepository extends JpaRepository<CategoriaEntity, Integer> {

    List<CategoriaEntity> findByEstado(Integer estado);
}
