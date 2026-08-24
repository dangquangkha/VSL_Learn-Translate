package com.vsl.vocabulary.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "signs")
public class Sign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "label_index", nullable = false, unique = true)
    private Integer labelIndex;

    @Column(name = "display_name_vi", nullable = false, length = 255)
    private String displayNameVi;

    @Column(nullable = false, length = 64)
    private String topic;

    @Column(name = "description_vi", columnDefinition = "TEXT")
    private String descriptionVi;

    @Column(name = "reference_clip_path", length = 255)
    private String referenceClipPath;

    @Column(name = "dictionary_source", nullable = false, length = 32)
    private String dictionarySource;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public Sign() {}

    /**
     * Dựng tối thiểu chỉ với id + code, dùng cho test và cho module learning tra
     * `code` -> id nội bộ. Ánh xạ JPA thật luôn đi qua constructor rỗng ở trên.
     */
    public static Sign of(Long id, String code) {
        Sign sign = new Sign();
        sign.id = id;
        sign.code = code;
        return sign;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public Integer getLabelIndex() { return labelIndex; }
    public void setLabelIndex(Integer labelIndex) { this.labelIndex = labelIndex; }

    public String getDisplayNameVi() { return displayNameVi; }
    public void setDisplayNameVi(String displayNameVi) { this.displayNameVi = displayNameVi; }

    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }

    public String getDescriptionVi() { return descriptionVi; }
    public void setDescriptionVi(String descriptionVi) { this.descriptionVi = descriptionVi; }

    public String getReferenceClipPath() { return referenceClipPath; }
    public void setReferenceClipPath(String referenceClipPath) { this.referenceClipPath = referenceClipPath; }

    public String getDictionarySource() { return dictionarySource; }
    public void setDictionarySource(String dictionarySource) { this.dictionarySource = dictionarySource; }

    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
}
