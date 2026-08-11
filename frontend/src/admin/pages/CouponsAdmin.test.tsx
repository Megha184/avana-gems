// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CouponsAdmin } from './CouponsAdmin'
import * as couponsApi from '../../api/admin/coupons'
import type { CouponDto } from '../../api/admin/coupons'
import { ApiClientError } from '../../api/client'

const activeCoupon: CouponDto = {
  id: 1,
  code: 'FESTIVE10',
  type: 'PERCENT',
  value: 10,
  minOrder: 500,
  validFrom: null,
  validTo: null,
  usageLimit: 100,
  usedCount: 4,
  active: true,
  createdAt: '2026-01-01T00:00:00Z',
}

const inactiveCoupon: CouponDto = {
  id: 2,
  code: 'OLDDEAL',
  type: 'FLAT',
  value: 250,
  minOrder: null,
  validFrom: null,
  validTo: null,
  usageLimit: null,
  usedCount: 12,
  active: false,
  createdAt: '2025-06-01T00:00:00Z',
}

beforeEach(() => {
  vi.spyOn(couponsApi, 'listCoupons').mockResolvedValue([activeCoupon, inactiveCoupon])
  vi.spyOn(couponsApi, 'createCoupon').mockResolvedValue(activeCoupon)
  vi.spyOn(couponsApi, 'updateCoupon').mockResolvedValue(activeCoupon)
  vi.spyOn(couponsApi, 'deactivateCoupon').mockResolvedValue(undefined)
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

describe('CouponsAdmin', () => {
  it('lists all coupons including inactive ones with their status', async () => {
    render(<CouponsAdmin />)

    await waitFor(() => expect(screen.getByText('FESTIVE10')).toBeInTheDocument())
    expect(screen.getByText('OLDDEAL')).toBeInTheDocument()
    expect(screen.getByText('Active')).toBeInTheDocument()
    expect(screen.getByText('Inactive')).toBeInTheDocument()
  })

  it('creates a coupon through the client and refetches the list', async () => {
    render(<CouponsAdmin />)
    await waitFor(() => expect(screen.getByText('FESTIVE10')).toBeInTheDocument())
    expect(couponsApi.listCoupons).toHaveBeenCalledTimes(1)

    await userEvent.type(screen.getByLabelText(/^code$/i), 'NEWYEAR20')
    await userEvent.selectOptions(screen.getByLabelText(/^type$/i), 'PERCENT')
    await userEvent.type(screen.getByLabelText(/^value$/i), '20')
    await userEvent.click(screen.getByRole('button', { name: /create coupon/i }))

    await waitFor(() =>
      expect(couponsApi.createCoupon).toHaveBeenCalledWith({
        code: 'NEWYEAR20',
        type: 'PERCENT',
        value: 20,
        minOrder: null,
        validFrom: null,
        validTo: null,
        usageLimit: null,
      }),
    )
    // Reflects the server response in the list before further actions (Req 7.4).
    await waitFor(() => expect(couponsApi.listCoupons).toHaveBeenCalledTimes(2))
  })

  it('shows a client-side validation message and does not call the API', async () => {
    render(<CouponsAdmin />)
    await waitFor(() => expect(screen.getByText('FESTIVE10')).toBeInTheDocument())

    await userEvent.type(screen.getByLabelText(/^code$/i), 'ab') // too short
    await userEvent.type(screen.getByLabelText(/^value$/i), '10')
    await userEvent.click(screen.getByRole('button', { name: /create coupon/i }))

    expect(
      await screen.findByText(/code must be 3–40 characters/i),
    ).toBeInTheDocument()
    expect(couponsApi.createCoupon).not.toHaveBeenCalled()
  })

  it('rejects a PERCENT value above 100 client-side', async () => {
    render(<CouponsAdmin />)
    await waitFor(() => expect(screen.getByText('FESTIVE10')).toBeInTheDocument())

    await userEvent.type(screen.getByLabelText(/^code$/i), 'BIGPCT')
    await userEvent.type(screen.getByLabelText(/^value$/i), '150')
    await userEvent.click(screen.getByRole('button', { name: /create coupon/i }))

    expect(await screen.findByText(/percent value cannot exceed 100/i)).toBeInTheDocument()
    expect(couponsApi.createCoupon).not.toHaveBeenCalled()
  })

  it('shows a server 409 error message and preserves the form input', async () => {
    vi.spyOn(couponsApi, 'createCoupon').mockRejectedValue(
      new ApiClientError('COUPON_CODE_TAKEN', 'A coupon with this code already exists.', 409),
    )
    render(<CouponsAdmin />)
    await waitFor(() => expect(screen.getByText('FESTIVE10')).toBeInTheDocument())

    await userEvent.type(screen.getByLabelText(/^code$/i), 'FESTIVE10')
    await userEvent.type(screen.getByLabelText(/^value$/i), '15')
    await userEvent.click(screen.getByRole('button', { name: /create coupon/i }))

    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
    expect(screen.getByRole('alert')).toHaveTextContent(/already exists/i)
    // The admin's unsaved input is preserved (Req 7.7).
    expect(screen.getByLabelText(/^code$/i)).toHaveValue('FESTIVE10')
    expect(screen.getByLabelText(/^value$/i)).toHaveValue(15)
  })

  it('deactivates a coupon and refetches the list', async () => {
    render(<CouponsAdmin />)
    await waitFor(() => expect(screen.getByText('FESTIVE10')).toBeInTheDocument())

    // Only the active coupon offers a deactivate action.
    const buttons = screen.getAllByRole('button', { name: /deactivate/i })
    expect(buttons).toHaveLength(1)
    await userEvent.click(buttons[0])

    await waitFor(() => expect(couponsApi.deactivateCoupon).toHaveBeenCalledWith(1))
    await waitFor(() => expect(couponsApi.listCoupons).toHaveBeenCalledTimes(2))
  })
})
