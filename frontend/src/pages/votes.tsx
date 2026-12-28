import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, ApiError } from '../lib/api'
import { date, localDateTime, number, options } from '../lib/format'
import { managers } from '../lib/permissions'
import { useListParams } from '../lib/hooks'
import { useApartment, useMe } from '../components/layout'
import {
  Badge,
  Button,
  Card,
  Confirm,
  Empty,
  FormModal,
  Icon,
  Notice,
  PageHeader,
  Pagination,
  QueryState,
  type Field,
} from '../components/ui'
import type { ApartmentRef, FormValues, Vote, VoteParticipation, VoteResults } from '../lib/types'
const voteFields: Field[] = [
  { name: 'title', label: 'Tiêu đề biểu quyết', required: true, maxLength: 200, wide: true },
  { name: 'description', label: 'Mô tả', type: 'textarea', maxLength: 10000, wide: true },
  { name: 'startDate', label: 'Bắt đầu nhận phiếu', type: 'datetime-local', required: true },
  {
    name: 'endDate',
    label: 'Kết thúc nhận phiếu',
    type: 'datetime-local',
    required: true,
    validate: (value, values) =>
      String(value) > String(values.startDate) || 'Thời gian kết thúc phải sau bắt đầu.',
  },
  {
    name: 'voteType',
    label: 'Loại biểu quyết',
    type: 'select',
    required: true,
    options: options(['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'YES_NO']),
  },
  {
    name: 'optionsText',
    label: 'Các phương án (mỗi dòng một phương án)',
    type: 'textarea',
    maxLength: 25050,
    wide: true,
    helper:
      'Từ 2 đến 50 phương án, tối đa 500 ký tự/phương án. Có / Không tự tạo phương án, hãy để trống ô này.',
    validate: (value, values) => {
      const lines = String(value || '')
        .split('\n')
        .map((v) => v.trim())
        .filter(Boolean)
      if (values.voteType === 'YES_NO')
        return !lines.length || 'Loại Có / Không tự tạo phương án. Vui lòng để trống.'
      return (
        (lines.length >= 2 && lines.length <= 50 && lines.every((l) => l.length <= 500)) ||
        'Cần từ 2 đến 50 phương án, mỗi phương án tối đa 500 ký tự.'
      )
    },
  },
]
export function votePayload(values: FormValues) {
  const { optionsText, ...rest } = values
  return rest.voteType === 'YES_NO'
    ? rest
    : {
        ...rest,
        options: String(optionsText || '')
          .split('\n')
          .map((v) => v.trim())
          .filter(Boolean),
      }
}
export function ballotPayload(vote: Vote, apartmentId: string, selection: string[]) {
  if (!apartmentId || !selection.length) throw new ApiError('Vui lòng chọn căn hộ và phương án.')
  if (selection.some((id) => !vote.options.some((o) => o.id === id)))
    throw new ApiError('Phương án không còn hợp lệ. Vui lòng tải lại.')
  if (vote.voteType === 'YES_NO') {
    const selected = vote.options.find((o) => o.id === selection[0])
    if (
      selection.length !== 1 ||
      !selected?.voteValue ||
      !['YES', 'NO'].includes(selected.voteValue)
    )
      throw new ApiError('Vui lòng chọn Có hoặc Không.')
    return { apartmentId, voteValue: selected.voteValue }
  }
  if (vote.voteType === 'SINGLE_CHOICE') {
    if (selection.length !== 1) throw new ApiError('Chỉ được chọn một phương án.')
    return { apartmentId, selectedOptionId: selection[0] }
  }
  return { apartmentId, selectedOptionIds: [...new Set(selection)] }
}
export function VotesPage() {
  const me = useMe(),
    management = managers.includes(me.role),
    state = useListParams(),
    [creating, setCreating] = useState(false),
    qc = useQueryClient(),
    params = {
      status: state.search.get('status') || undefined,
      voteType: state.search.get('voteType') || undefined,
    }
  const query = useQuery({
      queryKey: ['votes', 'list', params],
      queryFn: ({ signal }) => api<Vote[]>('/votes', { signal, params }),
    }),
    all = (query.data || []).filter(
      (v) => !state.q || v.title.toLocaleLowerCase('vi').includes(state.q.toLocaleLowerCase('vi')),
    ),
    items = all.slice(state.page * state.size, (state.page + 1) * state.size)
  return (
    <>
      <PageHeader
        title={management ? 'Biểu quyết cư dân' : 'Biểu quyết cộng đồng'}
        description={
          management
            ? 'Tạo cuộc biểu quyết và theo dõi sự tham gia của cộng đồng.'
            : 'Tiếng nói của bạn góp phần xây dựng nơi ở tốt hơn.'
        }
      >
        {management && (
          <Button onClick={() => setCreating(true)}>
            <Icon name="plus" tone="white" />
            Tạo biểu quyết
          </Button>
        )}
      </PageHeader>
      <div className="filters">
        <input
          type="search"
          aria-label="Tìm biểu quyết"
          placeholder="Tìm cuộc biểu quyết…"
          value={state.q}
          onChange={(e) => state.set('q', e.target.value)}
        />
        <select
          aria-label="Trạng thái biểu quyết"
          value={params.status || ''}
          onChange={(e) => state.set('status', e.target.value)}
        >
          <option value="">Tất cả trạng thái</option>
          {options(
            management
              ? ['DRAFT', 'ACTIVE', 'COMPLETED', 'CANCELLED']
              : ['ACTIVE', 'COMPLETED', 'CANCELLED'],
          ).map((o) => (
            <option key={o.value} value={o.value}>
              {o.value === 'ACTIVE' ? 'Đang mở' : o.label}
            </option>
          ))}
        </select>
        <select
          aria-label="Loại biểu quyết"
          value={params.voteType || ''}
          onChange={(e) => state.set('voteType', e.target.value)}
        >
          <option value="">Tất cả loại</option>
          {options(['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'YES_NO']).map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
      </div>
      <QueryState query={query}>
        <div className="stack">
          {!items.length && (
            <Card>
              <Empty title="Chưa có cuộc biểu quyết" />
            </Card>
          )}
          {items.map((v) => (
            <Link to={`/votes/${v.id}`} className="card list-card" key={v.id}>
              <div className="flex justify-between gap-3 items-start">
                <div>
                  <Badge value={v.status} label={v.statusDisplay} />
                  <h2 className="mt-5">{v.title}</h2>
                </div>
                <Icon name="chevron" />
              </div>
              <p className="text-muted mt-3 line-clamp-2">{v.description}</p>
              <div className="flex gap-6 flex-wrap mt-5 text-xs text-muted">
                <span>{v.voteTypeDisplay}</span>
                <span>Hạn bỏ phiếu: {date(v.endDate, true)}</span>
              </div>
            </Link>
          ))}
        </div>
        <Pagination
          page={state.page}
          size={state.size}
          total={all.length}
          totalPages={Math.ceil(all.length / state.size)}
          onChange={(p) => state.set('page', p)}
        />
      </QueryState>
      {creating && (
        <FormModal
          title="Tạo cuộc biểu quyết"
          description="Biểu quyết được lưu ở trạng thái bản nháp. Mở biểu quyết sau khi kiểm tra nội dung."
          fields={voteFields}
          defaults={{ voteType: 'SINGLE_CHOICE' }}
          onClose={() => setCreating(false)}
          onSubmit={async (values) => {
            await api('/votes', { method: 'POST', data: votePayload(values) })
            await qc.invalidateQueries({ queryKey: ['votes'] })
            toast.success('Đã tạo bản nháp biểu quyết.')
          }}
        />
      )}
    </>
  )
}
export function VoteDetailPage() {
  const { id } = useParams(),
    me = useMe(),
    workspaceApartment = useApartment(),
    management = managers.includes(me.role),
    resident = me.role === 'RESIDENT',
    qc = useQueryClient(),
    navigate = useNavigate(),
    [action, setAction] = useState(''),
    [selection, setSelection] = useState<string[]>([]),
    [apartmentId, setApartmentId] = useState('')
  const query = useQuery({
      queryKey: ['votes', 'detail', id],
      queryFn: ({ signal }) => api<Vote>(`/votes/${id}`, { signal }),
    }),
    vote = query.data
  const apartments = useQuery({
    queryKey: ['votes', 'apartments'],
    enabled: resident,
    queryFn: ({ signal }) => api<ApartmentRef[]>('/votes/my-apartments', { signal }),
  })
  const participation = useQuery({
    queryKey: ['votes', 'participation', id],
    enabled: resident && !!vote,
    queryFn: ({ signal }) => api<VoteParticipation>(`/votes/${id}/my-vote`, { signal }),
  })
  const results = useQuery({
    queryKey: ['votes', 'results', id],
    enabled: !!vote && (management || vote.status === 'COMPLETED'),
    queryFn: ({ signal }) => api<VoteResults>(`/votes/${id}/results`, { signal }),
  })
  const apt =
      apartments.data?.find((a) => a.id === apartmentId) ||
      apartments.data?.find((a) => a.id === workspaceApartment?.id) ||
      apartments.data?.[0],
    hasVoted = !!participation.data?.hasVoted,
    canVote =
      resident &&
      !!vote?.votingOpen &&
      !hasVoted &&
      !participation.isPending &&
      !participation.isError &&
      !!apt
  const invalidate = () => qc.invalidateQueries({ queryKey: ['votes'] })
  const status = async (next: string) => {
    await api(`/votes/${id}/status`, { method: 'PATCH', data: { status: next } })
    await invalidate()
    toast.success('Đã cập nhật cuộc biểu quyết.')
  }
  return (
    <>
      <PageHeader
        title={vote?.title || 'Chi tiết biểu quyết'}
        description={vote ? `${vote.voteTypeDisplay} · Kết thúc ${date(vote.endDate, true)}` : ''}
        back="/votes"
      >
        {management && vote?.status === 'DRAFT' && (
          <>
            <Button variant="secondary" onClick={() => setAction('edit')}>
              Chỉnh sửa bản nháp
            </Button>
            <Button onClick={() => setAction('open')}>Mở biểu quyết</Button>
            <Button variant="ghost" onClick={() => setAction('delete')}>
              Xóa bản nháp
            </Button>
          </>
        )}
        {management && vote?.status === 'ACTIVE' && (
          <Button onClick={() => setAction('complete')}>Đóng biểu quyết</Button>
        )}
        {management && vote && ['DRAFT', 'ACTIVE'].includes(vote.status) && (
          <Button variant="ghost" onClick={() => setAction('cancel')}>
            Hủy biểu quyết
          </Button>
        )}
      </PageHeader>
      <QueryState query={query}>
        {vote && (
          <div className="stack">
            <Card>
              <Badge value={vote.status} label={vote.statusDisplay} />
              {vote.description && <p className="content-text">{vote.description}</p>}
              <div className="text-muted text-sm my-6">
                {date(vote.startDate, true)} → {date(vote.endDate, true)}
              </div>
              {resident && participation.isError && (
                <Notice tone="warning">
                  Không tải được trạng thái phiếu của bạn.{' '}
                  <button className="underline" onClick={() => void participation.refetch()}>
                    Thử lại
                  </button>
                </Notice>
              )}
              {hasVoted ? (
                <Notice tone="success" title="Phiếu của bạn đã được ghi nhận">
                  Căn hộ {participation.data?.apartmentNumber} ·{' '}
                  {date(participation.data?.votedAt, true)}. Bạn không thể sửa hoặc rút phiếu.
                </Notice>
              ) : resident && !vote.votingOpen ? (
                <Notice tone="warning">
                  Cuộc biểu quyết hiện chưa nhận phiếu hoặc đã kết thúc.
                </Notice>
              ) : null}
              {canVote && apartments.data && apartments.data.length > 1 && (
                <div className="field mb-6 max-w-sm">
                  <label htmlFor="ballot-apartment">Căn hộ đại diện bỏ phiếu</label>
                  <select
                    id="ballot-apartment"
                    value={apt?.id || ''}
                    onChange={(e) => setApartmentId(e.target.value)}
                  >
                    {apartments.data.map((a) => (
                      <option key={a.id} value={a.id}>
                        {a.apartmentNumber}
                      </option>
                    ))}
                  </select>
                </div>
              )}
              {resident && apartments.isError && (
                <Notice tone="warning">
                  Không tải được danh sách căn hộ.{' '}
                  <button className="underline" onClick={() => void apartments.refetch()}>
                    Thử lại
                  </button>
                </Notice>
              )}
              <div className="stack mt-6" role="group" aria-label="Các phương án biểu quyết">
                {vote.options.map((o) => (
                  <label className="selection-option" key={o.id}>
                    <input
                      type={vote.voteType === 'MULTIPLE_CHOICE' ? 'checkbox' : 'radio'}
                      name="vote-option"
                      value={o.id}
                      disabled={!canVote}
                      checked={
                        hasVoted
                          ? participation.data!.selectedOptionIds.includes(o.id)
                          : selection.includes(o.id)
                      }
                      onChange={(e) =>
                        setSelection((previous) =>
                          vote.voteType === 'MULTIPLE_CHOICE'
                            ? e.target.checked
                              ? [...previous, o.id]
                              : previous.filter((id) => id !== o.id)
                            : [o.id],
                        )
                      }
                    />
                    <span>{o.optionText}</span>
                  </label>
                ))}
              </div>
              {resident && !hasVoted && (
                <div className="mt-7">
                  <p className="prose-note mb-5">
                    Mỗi tài khoản và mỗi căn hộ chỉ có một lượt bỏ phiếu.{' '}
                    {apt
                      ? `Phiếu đại diện căn hộ ${apt.apartmentNumber}.`
                      : 'Liên hệ BQL để liên kết căn hộ.'}
                  </p>
                  <Button
                    disabled={!canVote || !selection.length}
                    onClick={() => setAction('cast')}
                  >
                    Tiếp tục
                  </Button>
                </div>
              )}
            </Card>
            {(management || vote.status === 'COMPLETED') && (
              <Card>
                <h2 className="mb-6">Kết quả biểu quyết</h2>
                <QueryState query={results}>
                  {results.data && (
                    <>
                      <div className="stack">
                        {results.data.options.map((o) => (
                          <div key={o.id}>
                            <div className="flex justify-between gap-4">
                              <span>{o.optionText}</span>
                              <strong className="whitespace-nowrap">
                                {number(o.voteCount)} phiếu ·{' '}
                                {Number(o.percentage).toLocaleString('vi-VN')}%
                              </strong>
                            </div>
                            <div className="progress-track">
                              <div
                                style={{
                                  width: `${Math.max(0, Math.min(100, Number(o.percentage)))}%`,
                                }}
                              />
                            </div>
                          </div>
                        ))}
                      </div>
                      <div className="flex justify-between flex-wrap gap-3 border-t border-line mt-7 pt-5 text-sm">
                        <strong>{number(results.data.totalBallots)} phiếu bầu</strong>
                        <span className="text-muted">
                          {number(results.data.totalSelections)} lượt chọn
                        </span>
                      </div>
                      {vote.voteType === 'MULTIPLE_CHOICE' && (
                        <p className="prose-note mt-4">
                          Tỷ lệ tính trên tổng phiếu bầu; tổng các phương án có thể vượt 100%.
                        </p>
                      )}
                    </>
                  )}
                </QueryState>
              </Card>
            )}
            {resident && vote.status !== 'COMPLETED' && (
              <Notice>
                Kết quả được công bố cho cư dân sau khi BQL hoàn thành cuộc biểu quyết.
              </Notice>
            )}
          </div>
        )}
      </QueryState>
      {vote && action === 'edit' && (
        <FormModal
          title="Chỉnh sửa bản nháp"
          fields={voteFields}
          defaults={{
            title: vote.title,
            description: vote.description || '',
            startDate: localDateTime(vote.startDate),
            endDate: localDateTime(vote.endDate),
            voteType: vote.voteType,
            optionsText:
              vote.voteType === 'YES_NO' ? '' : vote.options.map((o) => o.optionText).join('\n'),
          }}
          onClose={() => setAction('')}
          onSubmit={async (values) => {
            await api(`/votes/${id}`, { method: 'PUT', data: votePayload(values) })
            await invalidate()
            toast.success('Đã cập nhật bản nháp.')
          }}
        />
      )}
      {action === 'open' && (
        <Confirm
          title="Mở biểu quyết?"
          description="Nội dung và các phương án sẽ không thể sửa sau khi công bố. Cư dân bỏ phiếu trong khoảng thời gian đã đặt."
          onClose={() => setAction('')}
          onConfirm={() => status('ACTIVE')}
        />
      )}
      {action === 'complete' && (
        <Confirm
          title="Kết thúc nhận phiếu?"
          description="Cuộc biểu quyết không thể mở lại. Kết quả sẽ được công bố cho cư dân."
          onClose={() => setAction('')}
          onConfirm={() => status('COMPLETED')}
        />
      )}
      {action === 'cancel' && (
        <Confirm
          title="Hủy cuộc biểu quyết?"
          description="Cuộc biểu quyết sẽ ngừng nhận phiếu và không thể mở lại."
          danger
          onClose={() => setAction('')}
          onConfirm={() => status('CANCELLED')}
        />
      )}
      {action === 'delete' && (
        <Confirm
          title="Xóa bản nháp biểu quyết?"
          description="Chỉ xóa được bản nháp chưa có phiếu."
          danger
          onClose={() => setAction('')}
          onConfirm={async () => {
            await api(`/votes/${id}`, { method: 'DELETE' })
            await invalidate()
            navigate('/votes')
            toast.success('Đã xóa bản nháp.')
          }}
        />
      )}
      {vote && apt && action === 'cast' && (
        <Confirm
          title="Xác nhận bỏ phiếu"
          description={`Căn hộ ${apt.apartmentNumber}. Lựa chọn: ${vote.options
            .filter((o) => selection.includes(o.id))
            .map((o) => o.optionText)
            .join('; ')}. Không thể sửa hoặc rút phiếu sau khi xác nhận.`}
          label="Xác nhận bỏ phiếu"
          onClose={() => setAction('')}
          onConfirm={async () => {
            await api(`/votes/${id}/ballots`, {
              method: 'POST',
              data: ballotPayload(vote, apt.id, selection),
            })
            await invalidate()
            toast.success('Phiếu của bạn đã được ghi nhận.')
          }}
        />
      )}
    </>
  )
}
