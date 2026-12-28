import { describe, expect, it } from 'vitest'
import { ballotPayload, votePayload } from './votes'
import { canAccess } from '../lib/permissions'
import type { Vote } from '../lib/types'
const vote = {
  voteType: 'SINGLE_CHOICE',
  options: [
    { id: 'a', voteValue: 'YES' },
    { id: 'b', voteValue: 'NO' },
  ],
} as Vote
describe('Ballots obey API contracts', () => {
  it('sends exactly one selectedOptionId for single choice', () =>
    expect(ballotPayload(vote, 'apt', ['b'])).toEqual({
      apartmentId: 'apt',
      selectedOptionId: 'b',
    }))
  it('deduplicates multiple choices and sends no scalar selection', () =>
    expect(ballotPayload({ ...vote, voteType: 'MULTIPLE_CHOICE' }, 'apt', ['a', 'b', 'a'])).toEqual(
      { apartmentId: 'apt', selectedOptionIds: ['a', 'b'] },
    ))
  it('sends YES/NO by option value rather than option index', () =>
    expect(ballotPayload({ ...vote, voteType: 'YES_NO' }, 'apt', ['b'])).toEqual({
      apartmentId: 'apt',
      voteValue: 'NO',
    }))
  it('rejects missing apartments, foreign options and multiple single selections', () => {
    expect(() => ballotPayload(vote, '', ['a'])).toThrow()
    expect(() => ballotPayload(vote, 'apt', ['foreign'])).toThrow()
    expect(() => ballotPayload(vote, 'apt', ['a', 'b'])).toThrow()
  })
  it('omits option text for YES_NO drafts', () =>
    expect(votePayload({ title: 'Title', voteType: 'YES_NO', optionsText: '' })).toEqual({
      title: 'Title',
      voteType: 'YES_NO',
    }))
  it('trims and removes blank lines in choice drafts', () =>
    expect(votePayload({ voteType: 'SINGLE_CHOICE', optionsText: ' A \n\n B ' })).toEqual({
      voteType: 'SINGLE_CHOICE',
      options: ['A', 'B'],
    }))
})
describe('Role-specific navigation', () => {
  it('restricts financial reports to admin and accountant', () => {
    expect(canAccess('ACCOUNTANT', 'financial')).toBe(true)
    expect(canAccess('MANAGER', 'financial')).toBe(false)
    expect(canAccess('RESIDENT', 'financial')).toBe(false)
  })
  it('keeps technicians in assigned work modules', () => {
    expect(canAccess('TECHNICIAN', 'maintenance')).toBe(true)
    expect(canAccess('TECHNICIAN', 'users')).toBe(false)
    expect(canAccess('TECHNICIAN', 'invoices')).toBe(false)
  })
})
