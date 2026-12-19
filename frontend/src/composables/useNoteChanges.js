// 列表拥有数据。详情和卡片只上报已经成功的操作。
export function useNoteChanges(rows) {
  return ({ id, deleted, ...changes }) => {
    const index = rows.value.findIndex(row => String(row.id) === String(id))
    if (index < 0) return
    if (deleted) rows.value.splice(index, 1)
    else Object.assign(rows.value[index], changes)
  }
}
