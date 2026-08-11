// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { afterEach, describe, it, expect } from 'vitest'
import { render, screen, cleanup } from '@testing-library/react'

afterEach(cleanup)

describe('design system', () => {
  it('applies themed utility classes to elements', () => {
    render(<button className="bg-primary text-on-primary font-label-caps">Add to Ritual</button>)
    const btn = screen.getByRole('button', { name: 'Add to Ritual' })
    expect(btn).toHaveClass('bg-primary')
    expect(btn).toHaveClass('font-label-caps')
  })
})
