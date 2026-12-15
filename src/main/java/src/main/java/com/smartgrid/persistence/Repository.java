/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Interface.java to edit this template
 */
package src.main.java.com.smartgrid.persistence;

/**
 *
 * @author hp
 */

import java.util.List;
import java.util.Optional;

public interface Repository<T, ID> {
    void save(T entity);
    void saveAll(List<T> entities);
    Optional<T> findById(ID id);
    List<T> findAll();
    void deleteById(ID id);
}
