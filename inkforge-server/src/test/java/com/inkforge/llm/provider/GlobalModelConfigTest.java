package com.inkforge.llm.provider;
import com.inkforge.llm.provider.controller.ProviderController;
import com.inkforge.llm.provider.dto.ProviderDtos;
import com.inkforge.llm.provider.entity.*;
import com.inkforge.llm.provider.repository.*;
import com.inkforge.config.SecurityKeyManager;
import com.inkforge.infra.config.AppConfigService;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class GlobalModelConfigTest {
 @Test void appliesEveryTextTaskAndPreservesEmbedding() {
  var providers=mock(LlmProviderConfigRepository.class);
  var models=mock(ModelConfigRepository.class);
  var manager=mock(ProviderManager.class);
  var registry=mock(LlmProviderRegistry.class);
  var cfg=new LlmProviderConfig();cfg.setId(8L);
  when(manager.requireProvider(8L)).thenReturn(cfg);
  when(registry.byType("ZHIPU")).thenReturn(Optional.of(mock(LlmProviderStrategy.class)));
  when(providers.save(any())).thenAnswer(i->i.getArgument(0));
  when(models.findByTaskType(anyString())).thenReturn(Optional.empty());
  var controller=new ProviderController(providers,models,manager,mock(ModelDiscoveryService.class),registry,mock(SecurityKeyManager.class),mock(AppConfigService.class));
  controller.saveGlobal(new ProviderDtos.GlobalRequest(8L,new ProviderDtos.UpsertRequest("mine","ZHIPU","https://example.com",null,List.of("old"),false),"chosen"));
  var capture=ArgumentCaptor.forClass(ModelConfig.class);verify(models,times(5)).save(capture.capture());
  assertEquals(Set.of("PLANNER","WRITER","EDITOR","REVISE","RETRO"),new HashSet<>(capture.getAllValues().stream().map(ModelConfig::getTaskType).toList()));
  capture.getAllValues().forEach(m->{assertEquals(8L,m.getProviderId());assertEquals("chosen",m.getModelName());});
  verify(models,never()).findByTaskType("EMBEDDING");verify(manager).setActiveProviderId(8L);
  assertEquals(List.of("chosen"),cfg.getModels());
 }
}
