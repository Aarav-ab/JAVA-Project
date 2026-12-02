package com.nagrikconnect.repository;

import java.util.List;
import java.util.Optional;

/**
 * Generic DAO contract for CRUD persistence operations.
 *
 * @param <T>  Domain entity type
 * @param <ID> Primary key type
 */
public interface CrudRepository<T, ID> {

    T save(T entity);

    Optional<T> findById(ID id);

    List<T> findAll();

    boolean deleteById(ID id);
}
