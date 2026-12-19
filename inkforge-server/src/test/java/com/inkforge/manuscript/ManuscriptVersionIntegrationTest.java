package com.inkforge.manuscript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.version.ManuscriptVersion;
import com.inkforge.manuscript.version.SaveConflictException;
import com.inkforge.manuscript.version.VersionService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-3 集成验收（真实 MySQL，事务回滚不留数据）。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class ManuscriptVersionIntegrationTest {

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private VersionService versionService;

    @Autowired
    private ManuscriptRepository manuscriptRepository;

    /** 验收：连续两次自动保存后版本表行数不变、content 已更新、content_updated_at 变化 */
    @Test
    void autoSaveProducesNoVersion() throws Exception {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        Instant base1 = created.contentUpdatedAt();

        ManuscriptDtos.SaveContentResponse r1 = versionService.saveContent(created.id(),
                new ManuscriptDtos.SaveContentRequest("标题一", "第一版正文", List.of("#Java"), base1));
        // 响应值 = 新基线；跨秒等待保证第二次保存的 contentUpdatedAt 可比
        Thread.sleep(1100);
        ManuscriptDtos.SaveContentResponse r2 = versionService.saveContent(created.id(),
                new ManuscriptDtos.SaveContentRequest("标题一", "第二版正文", List.of("#Java", "#AI"), r1.contentUpdatedAt()));

        assertThat(r2.contentUpdatedAt()).isAfter(r1.contentUpdatedAt());
        assertThat(versionService.listVersions(created.id())).isEmpty();
        assertThat(manuscriptService.detail(created.id()).content()).isEqualTo("第二版正文");
    }

    /** 验收：基于过期 baseUpdatedAt 保存 → 冲突异常（HTTP 409/10003 由异常映射层保障） */
    @Test
    void staleBaseUpdatedAtRejected() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);

        assertThatThrownBy(() -> versionService.saveContent(created.id(),
                new ManuscriptDtos.SaveContentRequest("标题", "内容",
                        List.of(), Instant.parse("2020-01-01T00:00:00Z"))))
                .isInstanceOf(SaveConflictException.class)
                .hasMessageContaining("baseUpdatedAt 过期");
    }

    /** 验收：手动保存 → 版本+1 且 source=MANUAL，currentVersionId 指向新版本 */
    @Test
    void manualSaveCreatesVersion() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        ManuscriptDtos.SaveContentResponse saved = versionService.saveContent(created.id(),
                new ManuscriptDtos.SaveContentRequest("标题V1", "段落甲\n段落乙", List.of("#Java"),
                        created.contentUpdatedAt()));

        ManuscriptDtos.VersionInfo v1 = versionService.saveVersion(created.id(), null);

        assertThat(v1.versionNo()).isEqualTo(1);
        assertThat(v1.source()).isEqualTo(ManuscriptVersion.SOURCE_MANUAL);
        assertThat(manuscriptService.detail(created.id()).currentVersionId()).isEqualTo(v1.id());

        // 再次手动保存：versionNo 递增
        ManuscriptDtos.VersionInfo v2 = versionService.saveVersion(created.id(), null);
        assertThat(v2.versionNo()).isEqualTo(2);
        assertThat(saved.contentUpdatedAt()).isNotNull();
    }

    /** 验收：回滚 v1 后当前内容与 v1 一致、新增 source=ROLLBACK 版本、历史逐字不变 */
    @Test
    void rollbackAppendsWithoutOverwritingHistory() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        versionService.saveContent(created.id(), new ManuscriptDtos.SaveContentRequest(
                "标题V1", "段落甲\n段落乙", List.of("#Java"), created.contentUpdatedAt()));
        ManuscriptDtos.VersionInfo v1 = versionService.saveVersion(created.id(), null);

        versionService.saveContent(created.id(), new ManuscriptDtos.SaveContentRequest(
                "标题V2", "段落甲\n段落乙\n段落丙", List.of("#Java", "#AI"), detailOf(created.id()).contentUpdatedAt()));
        versionService.saveVersion(created.id(), null);

        ManuscriptDtos.VersionInfo rolled = versionService.rollback(created.id(), v1.id());

        assertThat(rolled.versionNo()).isEqualTo(3);
        assertThat(rolled.source()).isEqualTo(ManuscriptVersion.SOURCE_ROLLBACK);
        assertThat(rolled.remark()).isEqualTo("回滚自版本1");

        // 当前内容与 v1 一致
        ManuscriptDtos.Detail after = detailOf(created.id());
        assertThat(after.content()).isEqualTo("段落甲\n段落乙");
        assertThat(after.title()).isEqualTo("标题V1");

        // 历史版本逐字不变：v2（三段）与 v1（两段）都还在
        List<ManuscriptDtos.VersionInfo> versions = versionService.listVersions(created.id());
        assertThat(versions).hasSize(3);
        assertThat(versions).extracting(ManuscriptDtos.VersionInfo::versionNo)
                .containsExactly(3, 2, 1);
    }

    /** 验收：diff 接口对两版本返回段落级增删改结构 */
    @Test
    void diffReturnsParagraphLevelOps() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        versionService.saveContent(created.id(), new ManuscriptDtos.SaveContentRequest(
                "T", "段落甲\n段落乙\n段落丙", List.of(), created.contentUpdatedAt()));
        ManuscriptDtos.VersionInfo v1 = versionService.saveVersion(created.id(), null);
        versionService.saveContent(created.id(), new ManuscriptDtos.SaveContentRequest(
                "T", "段落甲\n段落新乙\n段落丙\n段落丁", List.of(), detailOf(created.id()).contentUpdatedAt()));
        ManuscriptDtos.VersionInfo v2 = versionService.saveVersion(created.id(), null);

        ManuscriptDtos.DiffResponse diff = versionService.diff(created.id(), v2.id(), v1.id());

        // v1 → v2：乙改新乙（DELETE+INSERT），丁新增（INSERT）
        List<String> ops = diff.ops().stream().map(op -> op.op() + ":" + op.text()).toList();
        assertThat(ops).containsSubsequence("DELETE:段落乙", "INSERT:段落新乙", "INSERT:段落丁");
        assertThat(diff.ops()).anySatisfy(op -> assertThat(op.op()).isEqualTo("EQUAL"));
    }

    private ManuscriptDtos.Detail detailOf(Long id) {
        return manuscriptService.detail(id);
    }
}