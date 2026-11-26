import { expect, test } from '@playwright/test'

const apiBaseUrl = process.env.E2E_API_URL ?? 'http://localhost:8080/api/v1'

test('registers, rejects bad credentials, persists a reservation, and cancels it', async ({ page, request }) => {
  const unauthenticated = await request.get(`${apiBaseUrl}/reservations`)
  expect(unauthenticated.status()).toBe(401)

  const productResponse = await request.get(`${apiBaseUrl}/products?page=0&size=100`)
  expect(productResponse.ok()).toBeTruthy()
  const productEnvelope = await productResponse.json()
  const products: Array<{ id: number; name: string }> = productEnvelope.data.content
  let reservableProduct: { id: number; name: string } | undefined
  for (const product of products) {
    const inventoryResponse = await request.get(`${apiBaseUrl}/products/${product.id}/inventory`)
    if (!inventoryResponse.ok()) continue
    const inventory = (await inventoryResponse.json()).data
    if (inventory.availableQuantity > 0) {
      reservableProduct = product
      break
    }
  }
  expect(reservableProduct, 'development seed data should have at least one product with stock').toBeDefined()

  const username = `e2e-${Date.now()}`
  const email = `${username}@stocklock.test`
  const password = 'E2E-valid-password-21'
  await page.goto('/')
  await page.getByRole('button', { name: 'Create account' }).click()
  await page.getByRole('textbox', { name: 'Email address' }).fill(email)
  await page.getByRole('textbox', { name: 'Username' }).fill(username)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Create your account' }).click()

  await expect(page.getByRole('heading', { name: /Find your next move/ })).toBeVisible()
  const productCard = page.locator('.product-card').filter({ hasText: reservableProduct!.name })
  await expect(productCard).toBeVisible()
  await productCard.click()
  const productDialog = page.locator('.product-dialog')
  await expect(productDialog).toBeVisible()
  await productDialog.getByRole('button', { name: /Reserve units/ }).click()
  await expect(productDialog).toBeHidden()
  await expect(page.getByRole('status')).toContainText('reserved')

  await page.getByRole('button', { name: 'My reservations' }).click()
  const reservationRow = page.locator('.reservation-row').filter({ hasText: reservableProduct!.name })
  await expect(reservationRow).toBeVisible()
  await expect(reservationRow.locator('.status-badge')).toHaveText('Pending')

  await page.reload()
  await page.getByRole('button', { name: 'My reservations' }).click()
  const persistedReservation = page.locator('.reservation-row').filter({ hasText: reservableProduct!.name })
  await expect(persistedReservation).toBeVisible()
  await expect(persistedReservation.locator('.status-badge')).toHaveText('Pending')

  await page.locator('.profile-logout').click()
  await page.getByRole('textbox', { name: 'Username' }).fill(username)
  await page.getByLabel('Password').fill('incorrect-password')
  await page.getByRole('button', { name: 'Sign in to workspace' }).click()
  await expect(page.getByRole('alert')).toBeVisible()
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign in to workspace' }).click()
  await expect(page.getByRole('heading', { name: /Find your next move/ })).toBeVisible()
  await page.getByRole('button', { name: 'My reservations' }).click()

  const reservationAfterLogin = page.locator('.reservation-row').filter({ hasText: reservableProduct!.name })
  await expect(reservationAfterLogin).toBeVisible()
  await reservationAfterLogin.getByRole('button', { name: 'Cancel' }).click()
  await expect(reservationAfterLogin.locator('.status-badge')).toHaveText('Cancelled')

  await page.reload()
  await page.getByRole('button', { name: 'My reservations' }).click()
  const cancelledReservation = page.locator('.reservation-row').filter({ hasText: reservableProduct!.name })
  await expect(cancelledReservation.locator('.status-badge')).toHaveText('Cancelled')
})
