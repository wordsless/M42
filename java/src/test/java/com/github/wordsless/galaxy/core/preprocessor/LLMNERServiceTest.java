package com.github.wordsless.galaxy.core.preprocessor;

import com.github.wordsless.galaxy.core.engine.ChatModelDelegator;
import com.github.wordsless.galaxy.core.engine.ChatModelRequestTemplate;
import com.github.wordsless.galaxy.core.entity.NER;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LLMNERServiceTest {

    @Mock
    private ChatModelDelegator delegator;

    private ChatModelRequestTemplate nerTemplate;
    private LLMNERService service;

    @BeforeEach
    void setUp() {
        nerTemplate = new ChatModelRequestTemplate();
        nerTemplate.setRole("NER");
        nerTemplate.setTask("Extract entities");
        service = new LLMNERService(delegator, nerTemplate);
    }

    @Test
    @DisplayName("extract should return entities from JSON array response")
    void extractBasic() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[{\"name\": \"Apple\", \"type\": \"ORG\"}, {\"name\": \"Tim Cook\", \"type\": \"PERSON\"}]");

        List<NER> result = service.extract("Apple was founded by Steve Jobs. Tim Cook is the CEO.");

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getText()).isEqualTo("Apple");
        assertThat(result.get(0).getEntity()).isEqualTo("ORG");
        assertThat(result.get(1).getText()).isEqualTo("Tim Cook");
        assertThat(result.get(1).getEntity()).isEqualTo("PERSON");
        verify(delegator).delegate(any(ChatModelRequestTemplate.class), isNull());
    }

    @Test
    @DisplayName("extract should return empty list for null input")
    void extractNullInput() {
        List<NER> result = service.extract(null);
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("extract should return empty list for blank input")
    void extractBlankInput() {
        List<NER> result = service.extract("   ");
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("extract should return empty list when LLM returns null")
    void extractNullLmResult() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull())).thenReturn(null);

        List<NER> result = service.extract("Some text");
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("extract should return empty list when LLM returns blank")
    void extractBlankLmResult() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull())).thenReturn("");

        List<NER> result = service.extract("Some text");
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("extract should return empty list when delegator is null")
    void extractNullDelegator() {
        LLMNERService nullService = new LLMNERService(null, nerTemplate);
        List<NER> result = nullService.extract("Some text");
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("extract should return empty list when template is null")
    void extractNullTemplate() {
        LLMNERService nullService = new LLMNERService(delegator, null);
        List<NER> result = nullService.extract("Some text");
        assertThat(result).isEmpty();
        verifyNoInteractions(delegator);
    }

    @Test
    @DisplayName("extract should handle LLM failure gracefully")
    void extractLmFailure() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenThrow(new RuntimeException("LLM error"));

        List<NER> result = service.extract("Some text");
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("extract should handle entities wrapped in objects format")
    void extractEntitiesObject() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("{\"entities\": [{\"name\": \"AI\", \"type\": \"CONCEPT\"}]}");

        List<NER> result = service.extract("Artificial Intelligence");
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getText()).isEqualTo("AI");
        assertThat(result.get(0).getEntity()).isEqualTo("CONCEPT");
    }

    @Test
    @DisplayName("extract should handle plain string array without type")
    void extractPlainArray() {
        when(delegator.delegate(any(ChatModelRequestTemplate.class), isNull()))
                .thenReturn("[\"Entity1\", \"Entity2\"]");

        List<NER> result = service.extract("Some text");
        assertThat(result).hasSize(2);
        assertThat(result.get(0).getText()).isEqualTo("Entity1");
        assertThat(result.get(0).getEntity()).isEqualTo("ENTITY");
    }
}
