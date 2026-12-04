package com.jalsetu.cleanup;

import com.jalsetu.auth.User;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name="cleanup_evidence") @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CleanupEvidence {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false, fetch=FetchType.LAZY) @JoinColumn(name="contribution_id", nullable=false) private CleanupContribution contribution;
    @ManyToOne(optional=false, fetch=FetchType.LAZY) @JoinColumn(name="uploaded_by_id", nullable=false) private User uploadedBy;
    @Column(nullable=false, length=20) private String stage;
    @Column(name="file_name", nullable=false, unique=true, length=255) private String fileName;
    @Column(name="original_file_name", nullable=false, length=255) private String originalFileName;
    @Column(name="content_type", nullable=false, length=100) private String contentType;
    @Column(name="file_size", nullable=false) private Long fileSize;
    @Column(name="storage_path", nullable=false, length=500) private String storagePath;
    @Column(name="created_at", nullable=false, updatable=false) @Builder.Default private Instant createdAt=Instant.now();
}
