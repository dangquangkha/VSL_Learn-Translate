package com.vsl.vocabulary.service;

import com.vsl.common.api.ApiException;
import com.vsl.vocabulary.dto.SignDetailDTO;
import com.vsl.vocabulary.dto.SignSummaryDTO;
import com.vsl.vocabulary.dto.TopicGroupDTO;
import com.vsl.vocabulary.entity.Sign;
import com.vsl.vocabulary.repository.SignRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class SignService {

    private final SignRepository signRepository;

    public SignService(SignRepository signRepository) {
        this.signRepository = signRepository;
    }

    public List<TopicGroupDTO> getAllSigns() {
        // Get unique topics in order
        var topics = List.of("Chào hỏi", "Gia đình", "Cảm xúc", "Con người & nơi chốn");

        return topics.stream()
                .map(topic -> {
                    var signs = signRepository.findByTopicOrderByDisplayOrder(topic);
                    var dtos = signs.stream()
                            .map(this::toSignSummaryDTO)
                            .toList();
                    return new TopicGroupDTO(topic, dtos);
                })
                .toList();
    }

    public Optional<SignDetailDTO> findByCode(String code) {
        return signRepository.findByCode(code)
                .map(this::toSignDetailDTO);
    }

    public SignDetailDTO getSignDetailOrThrow(String code) {
        return signRepository.findByCode(code)
                .map(this::toSignDetailDTO)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SIGN_NOT_FOUND",
                        "The requested sign does not exist"));
    }

    private SignSummaryDTO toSignSummaryDTO(Sign sign) {
        boolean hasClip = sign.getReferenceClipPath() != null && !sign.getReferenceClipPath().isEmpty();
        return new SignSummaryDTO(
                sign.getCode(),
                sign.getLabelIndex(),
                sign.getDisplayNameVi(),
                hasClip,
                sign.getDictionarySource()
        );
    }

    private SignDetailDTO toSignDetailDTO(Sign sign) {
        return new SignDetailDTO(
                sign.getCode(),
                sign.getLabelIndex(),
                sign.getDisplayNameVi(),
                sign.getTopic(),
                sign.getDescriptionVi(),
                sign.getReferenceClipPath(),
                sign.getDictionarySource()
        );
    }
}
