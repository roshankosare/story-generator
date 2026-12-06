package com.sg.api.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stories")
public class Story {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 255)
	private String title;

	@Column(columnDefinition = "TEXT")
	private String premise;

	@Column(length = 100)
	private String genre;

	@Column(length = 100)
	private String tone;

	@Column(length = 150)
	private String writingStyle;

	@Column(length = 100)
	private String targetAudience;

	@Column(columnDefinition = "TEXT")
	private String content;

	private Integer wordCount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private StoryStatus status = StoryStatus.DRAFT;

	@OneToOne(mappedBy = "story", cascade = CascadeType.ALL, orphanRemoval = true)
	private Plot plot;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@Column(nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
		if (this.status == null) {
			this.status = StoryStatus.DRAFT;
		}
		recomputeWordCount();
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
		recomputeWordCount();
	}

	public void recomputeWordCount() {
		if (this.content == null || this.content.isBlank()) {
			this.wordCount = 0;
		}
		else {
			this.wordCount = this.content.trim().split("\\s+").length;
		}
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getPremise() {
		return premise;
	}

	public void setPremise(String premise) {
		this.premise = premise;
	}

	public String getGenre() {
		return genre;
	}

	public void setGenre(String genre) {
		this.genre = genre;
	}

	public String getTone() {
		return tone;
	}

	public void setTone(String tone) {
		this.tone = tone;
	}

	public String getWritingStyle() {
		return writingStyle;
	}

	public void setWritingStyle(String writingStyle) {
		this.writingStyle = writingStyle;
	}

	public String getTargetAudience() {
		return targetAudience;
	}

	public void setTargetAudience(String targetAudience) {
		this.targetAudience = targetAudience;
	}

	public String getContent() {
		return content;
	}

	public void setContent(String content) {
		this.content = content;
		recomputeWordCount();
	}

	public Integer getWordCount() {
		return wordCount;
	}

	public void setWordCount(Integer wordCount) {
		this.wordCount = wordCount;
	}

	public StoryStatus getStatus() {
		return status;
	}

	public void setStatus(StoryStatus status) {
		this.status = status;
	}

	public Plot getPlot() {
		return plot;
	}

	public void setPlot(Plot plot) {
		this.plot = plot;
		if (plot != null && plot.getStory() != this) {
			plot.setStory(this);
		}
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}
}
