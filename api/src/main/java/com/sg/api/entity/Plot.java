package com.sg.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "plots")
public class Plot {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "story_id", nullable = false, unique = true)
	private Story story;

	@Column(columnDefinition = "TEXT")
	private String summary;

	@Column(columnDefinition = "TEXT")
	private String centralConflict;

	@Column(columnDefinition = "TEXT")
	private String incitingIncident;

	@Column(columnDefinition = "TEXT")
	private String risingAction;

	@Column(columnDefinition = "TEXT")
	private String climax;

	@Column(columnDefinition = "TEXT")
	private String fallingAction;

	@Column(columnDefinition = "TEXT")
	private String resolution;

	@Column(length = 500)
	private String themes;

	@Column(columnDefinition = "TEXT")
	private String characters;

	@Column(columnDefinition = "TEXT")
	private String worldDetails;

	@Column(columnDefinition = "TEXT")
	private String plotBeats;

	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@Column(nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Story getStory() {
		return story;
	}

	public void setStory(Story story) {
		this.story = story;
	}

	public String getSummary() {
		return summary;
	}

	public void setSummary(String summary) {
		this.summary = summary;
	}

	public String getCentralConflict() {
		return centralConflict;
	}

	public void setCentralConflict(String centralConflict) {
		this.centralConflict = centralConflict;
	}

	public String getIncitingIncident() {
		return incitingIncident;
	}

	public void setIncitingIncident(String incitingIncident) {
		this.incitingIncident = incitingIncident;
	}

	public String getRisingAction() {
		return risingAction;
	}

	public void setRisingAction(String risingAction) {
		this.risingAction = risingAction;
	}

	public String getClimax() {
		return climax;
	}

	public void setClimax(String climax) {
		this.climax = climax;
	}

	public String getFallingAction() {
		return fallingAction;
	}

	public void setFallingAction(String fallingAction) {
		this.fallingAction = fallingAction;
	}

	public String getResolution() {
		return resolution;
	}

	public void setResolution(String resolution) {
		this.resolution = resolution;
	}

	public String getThemes() {
		return themes;
	}

	public void setThemes(String themes) {
		this.themes = themes;
	}

	public String getCharacters() {
		return characters;
	}

	public void setCharacters(String characters) {
		this.characters = characters;
	}

	public String getWorldDetails() {
		return worldDetails;
	}

	public void setWorldDetails(String worldDetails) {
		this.worldDetails = worldDetails;
	}

	public String getPlotBeats() {
		return plotBeats;
	}

	public void setPlotBeats(String plotBeats) {
		this.plotBeats = plotBeats;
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
