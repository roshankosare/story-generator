package com.sg.api.repository;

import com.sg.api.entity.Story;
import com.sg.api.entity.StoryStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StoryRepository extends JpaRepository<Story, Long> {

	List<Story> findAllByOrderByUpdatedAtDesc();

	List<Story> findByStatusOrderByUpdatedAtDesc(StoryStatus status);
}
