package com.wxcount.framework.infra.llm;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatModelContractTest {

  @Mock private ChatModel chatModel;

  @Test
  @DisplayName("call(Prompt) 返回非空 ChatResponse")
  void call_returnsChatResponse() {
    when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));

    ChatResponse response = chatModel.call(new Prompt("ping"));

    assertThat(response).isNotNull();
  }

  @Test
  @DisplayName("stream(Prompt) 返回 Flux<ChatResponse>，逐 chunk 可收集")
  void stream_returnsFluxOfChatResponse() {
    ChatResponse chunk = new ChatResponse(List.of());
    when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk));

    Flux<ChatResponse> flux = chatModel.stream(new Prompt("ping"));

    assertThat(flux.collectList().block()).containsExactly(chunk);
  }
}
