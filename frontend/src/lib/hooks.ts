import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
export function useDebounced<T>(value: T, delay = 300) {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(timer)
  }, [value, delay])
  return debounced
}
export function useListParams(defaultSort = 'createTime,desc') {
  const [search, setSearch] = useSearchParams()
  const requestedPage = Number(search.get('page'))
  const page = Number.isSafeInteger(requestedPage) && requestedPage >= 0 ? requestedPage : 0,
    size = 12,
    q = search.get('q') || '',
    sort = search.get('sort') || defaultSort
  const set = (name: string, value: string | number) => {
    setSearch(
      (previous) => {
        const next = new URLSearchParams(previous)
        if (String(value)) next.set(name, String(value))
        else next.delete(name)
        if (name !== 'page') next.delete('page')
        return next
      },
      { replace: true },
    )
  }
  return { search, page, size, q, sort, set }
}
