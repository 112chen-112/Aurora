package com.quanxiaoha.xiaohashu.search.service;

import java.io.IOException;
import java.util.List;

public interface IndexSyncService {

    void syncNoteIndex(Long noteId) throws IOException;

    void syncNoteIndexBatch(List<Long> noteIds) throws IOException;

    void syncUserIndex(Long userId) throws IOException;

    void syncUserIndexBatch(List<Long> userIds) throws IOException;
}
