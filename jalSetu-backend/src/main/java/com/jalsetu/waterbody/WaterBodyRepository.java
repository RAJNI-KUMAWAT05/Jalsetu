package com.jalsetu.waterbody;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WaterBodyRepository extends JpaRepository<WaterBody, Long> {
    Optional<WaterBody> findByCode(String code);
    long countByIsIllustrativeFalse();
}
