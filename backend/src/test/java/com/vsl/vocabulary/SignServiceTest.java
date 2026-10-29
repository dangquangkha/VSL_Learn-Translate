package com.vsl.vocabulary;

import com.vsl.vocabulary.dto.SignDetailDTO;
import com.vsl.vocabulary.dto.SignSummaryDTO;
import com.vsl.vocabulary.dto.TopicGroupDTO;
import com.vsl.vocabulary.entity.Sign;
import com.vsl.vocabulary.repository.SignRepository;
import com.vsl.vocabulary.service.SignService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SignServiceTest {

    @Mock
    private SignRepository signRepository;

    private SignService signService;

    @BeforeEach
    void setUp() {
        signService = new SignService(signRepository);
    }

    private Sign createSign(String code, int labelIndex, String displayNameVi, String topic,
                             String referenceClipPath, int displayOrder) {
        Sign sign = new Sign();
        sign.setCode(code);
        sign.setLabelIndex(labelIndex);
        sign.setDisplayNameVi(displayNameVi);
        sign.setTopic(topic);
        sign.setDescriptionVi(null);
        sign.setReferenceClipPath(referenceClipPath);
        sign.setDictionarySource("QIPEDC");
        sign.setDisplayOrder(displayOrder);
        return sign;
    }

    private List<Sign> getMockSigns() {
        return List.of(
                createSign("chao", 1, "Chào", "Chào hỏi", "/reference/chao.vslm", 1),
                createSign("xin_loi", 3, "Xin lỗi", "Chào hỏi", "/reference/xin_loi.vslm", 2),
                createSign("tam_biet", 4, "Tạm biệt", "Chào hỏi", "/reference/tam_biet.vslm", 3),
                createSign("bo", 22, "Bố", "Gia đình", "/reference/bo.vslm", 1),
                createSign("me", 23, "Mẹ (má)", "Gia đình", "/reference/me.vslm", 2),
                createSign("them", 42, "Thèm", "Cảm xúc", null, 1),
                createSign("buc_minh", 44, "Bực mình", "Cảm xúc", null, 2),
                createSign("mu_chu", 43, "Mù chữ", "Con người & nơi chốn", "/reference/mu_chu.vslm", 1),
                createSign("nuoc_viet_nam", 45, "Nước Việt Nam", "Con người & nơi chốn", null, 2),
                createSign("nguoi_nuoc_ngoai", 46, "Người nước ngoài", "Con người & nơi chốn", null, 3)
        );
    }

    @Test
    void traVe10KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var flatSigns = response.stream()
                .flatMap(group -> group.signs().stream())
                .toList();
        assertThat(flatSigns).hasSize(10);
    }

    @Test
    void nhoThanhDung4ChuDe() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        assertThat(response).hasSize(4);

        var topics = response.stream().map(TopicGroupDTO::topic).toList();
        assertThat(topics).containsExactly("Chào hỏi", "Gia đình", "Cảm xúc", "Con người & nơi chốn");
    }

    @Test
    void chaohoi_3KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var chaohoiGroup = response.stream()
                .filter(g -> g.topic().equals("Chào hỏi"))
                .findFirst()
                .orElseThrow();
        assertThat(chaohoiGroup.signs()).hasSize(3);

        var codes = chaohoiGroup.signs().stream().map(SignSummaryDTO::code).toList();
        assertThat(codes).containsExactly("chao", "xin_loi", "tam_biet");
    }

    @Test
    void giadinh_2KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var giadinhGroup = response.stream()
                .filter(g -> g.topic().equals("Gia đình"))
                .findFirst()
                .orElseThrow();
        assertThat(giadinhGroup.signs()).hasSize(2);

        var codes = giadinhGroup.signs().stream().map(SignSummaryDTO::code).toList();
        assertThat(codes).containsExactly("bo", "me");
    }

    @Test
    void camxuc_2KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var camxucGroup = response.stream()
                .filter(g -> g.topic().equals("Cảm xúc"))
                .findFirst()
                .orElseThrow();
        assertThat(camxucGroup.signs()).hasSize(2);

        var codes = camxucGroup.signs().stream().map(SignSummaryDTO::code).toList();
        assertThat(codes).containsExactly("them", "buc_minh");
    }

    @Test
    void conNguoiVaNoiChon_3KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var noichonGroup = response.stream()
                .filter(g -> g.topic().equals("Con người & nơi chốn"))
                .findFirst()
                .orElseThrow();
        assertThat(noichonGroup.signs()).hasSize(3);

        var codes = noichonGroup.signs().stream().map(SignSummaryDTO::code).toList();
        assertThat(codes).containsExactly("mu_chu", "nuoc_viet_nam", "nguoi_nuoc_ngoai");
    }

    @Test
    void coClipMauTrue_6KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var withClips = response.stream()
                .flatMap(g -> g.signs().stream())
                .filter(SignSummaryDTO::hasReferenceClip)
                .map(SignSummaryDTO::code)
                .toList();

        assertThat(withClips).containsExactlyInAnyOrder("chao", "xin_loi", "tam_biet", "bo", "me", "mu_chu");
    }

    @Test
    void coClipMauFalse_4KyHieu() {
        List<Sign> allSigns = getMockSigns();
        when(signRepository.findByTopicOrderByDisplayOrder("Chào hỏi"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Chào hỏi")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Gia đình"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Gia đình")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Cảm xúc"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Cảm xúc")).toList());
        when(signRepository.findByTopicOrderByDisplayOrder("Con người & nơi chốn"))
                .thenReturn(allSigns.stream().filter(s -> s.getTopic().equals("Con người & nơi chốn")).toList());

        var response = signService.getAllSigns();
        var withoutClips = response.stream()
                .flatMap(g -> g.signs().stream())
                .filter(s -> !s.hasReferenceClip())
                .map(SignSummaryDTO::code)
                .toList();

        assertThat(withoutClips).containsExactlyInAnyOrder("them", "buc_minh", "nuoc_viet_nam", "nguoi_nuoc_ngoai");
    }

    @Test
    void findByCode_chao() {
        List<Sign> allSigns = getMockSigns();
        Sign chaoSign = allSigns.stream().filter(s -> s.getCode().equals("chao")).findFirst().orElseThrow();
        when(signRepository.findByCode("chao")).thenReturn(Optional.of(chaoSign));

        Optional<SignDetailDTO> sign = signService.findByCode("chao");
        assertThat(sign).isPresent();
        assertThat(sign.get().code()).isEqualTo("chao");
        assertThat(sign.get().labelIndex()).isEqualTo(1);
        assertThat(sign.get().displayNameVi()).isEqualTo("Chào");
        assertThat(sign.get().topic()).isEqualTo("Chào hỏi");
        assertThat(sign.get().descriptionVi()).isNull();
        assertThat(sign.get().referenceClipPath()).isEqualTo("/reference/chao.vslm");
        assertThat(sign.get().dictionarySource()).isEqualTo("QIPEDC");
    }

    @Test
    void findByCode_them_NoClip() {
        List<Sign> allSigns = getMockSigns();
        Sign themSign = allSigns.stream().filter(s -> s.getCode().equals("them")).findFirst().orElseThrow();
        when(signRepository.findByCode("them")).thenReturn(Optional.of(themSign));

        Optional<SignDetailDTO> sign = signService.findByCode("them");
        assertThat(sign).isPresent();
        assertThat(sign.get().code()).isEqualTo("them");
        assertThat(sign.get().referenceClipPath()).isNull();
    }

    @Test
    void findByCode_NotFound() {
        when(signRepository.findByCode("khong_ton_tai")).thenReturn(Optional.empty());
        Optional<SignDetailDTO> sign = signService.findByCode("khong_ton_tai");
        assertThat(sign).isEmpty();
    }
}
