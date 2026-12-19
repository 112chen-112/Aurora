package com.quanxiaoha.xiaohashu.note.biz.service;

import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.xiaohashu.note.biz.model.vo.*;

public interface NoteService {

    Response<?> publishNote(PublishNoteReqVO publishNoteReqVO);

    Response<FindNoteDetailRespVO> findNoteDetailById(FindNoteDetailReqVO findNoteDetailReqVO);

    Response<?> updateNote(UpdateNoteReqVO updateNoteReqVO);

    void deleteLocalNoteCache(Long noteId);

    Response<?> deleteNote(DeleteNoteReqVO deleteNoteReqVO);

    Response<?> visibleOnlyMe(UpdateNoteVisibleOnlyMeReqVO updateNoteVisibleOnlyMeReqVO);

    Response<?> setNoteTop(TopNoteReqVO topNoteReqVO);

    Response<?> likeNote(LikeNoteReqVO likeNoteReqVO);

    public Response<?> unlikeNote(UnlikeNoteReqVO unlikeNoteReqVO);

    public Response<?> collectNote(CollectNoteReqVO collectNoteReqVO);

    public Response<?> unCollect(UnCollectNoteVO unCollectNoteVO);
}
