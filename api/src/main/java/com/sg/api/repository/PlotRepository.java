package com.sg.api.repository;

import com.sg.api.entity.Plot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlotRepository extends JpaRepository<Plot, Long> {

	Optional<Plot> findByStoryId(Long storyId);
}
