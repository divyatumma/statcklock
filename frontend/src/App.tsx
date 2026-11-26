import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent, type ReactNode } from 'react'
import {
  ArrowRight,
  ArrowUpRight,
  Boxes,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  CircleAlert,
  Clock3,
  Command,
  Eye,
  EyeOff,
  Filter,
  LoaderCircle,
  LogOut,
  Package,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  ShieldCheck,
  ShoppingBag,
  Sparkles,
  TicketCheck,
  X,
} from 'lucide-react'
import { api } from './api'
import { AuthProvider, useAuth } from './auth'
import type { Inventory, Product, Reservation, ReservationStatus } from './types'
import './App.css'

type View = 'catalog' | 'reservations' | 'admin'

function messageFrom(error: unknown) {
  return error instanceof Error ? error.message : 'Something went wrong. Please try again.'
}

function formatCurrency(value: number) {
  return new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(value)
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat('en', { month: 'short', day: 'numeric', year: 'numeric' }).format(
    new Date(value),
  )
}

function App() {
  return (
    <AuthProvider>
      <StockLockApp />
    </AuthProvider>
  )
}

function StockLockApp() {
  const { session, signOut } = useAuth()
  const [view, setView] = useState<View>('catalog')
  const [toast, setToast] = useState<{ text: string; tone: 'success' | 'error' } | null>(null)
  const [refreshKey, setRefreshKey] = useState(0)
  const toastTimer = useRef<number | null>(null)
  const admin = session?.role === 'ADMIN'

  const notify = useCallback((text: string, tone: 'success' | 'error' = 'success') => {
    setToast({ text, tone })
    if (toastTimer.current !== null) window.clearTimeout(toastTimer.current)
    toastTimer.current = window.setTimeout(() => setToast(null), 4200)
  }, [])

  useEffect(() => () => {
    if (toastTimer.current !== null) window.clearTimeout(toastTimer.current)
  }, [])

  useEffect(() => {
    if (!admin && view === 'admin') setView('catalog')
  }, [admin, view])

  if (!session) return <AuthScreen />

  const navItems = [
    { id: 'catalog' as const, label: 'Catalogue', icon: ShoppingBag },
    { id: 'reservations' as const, label: 'My reservations', icon: TicketCheck },
    ...(admin ? [{ id: 'admin' as const, label: 'Inventory admin', icon: Boxes }] : []),
  ]

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#" onClick={(event) => { event.preventDefault(); setView('catalog') }}>
          <span className="brand-mark"><Command size={19} strokeWidth={2.5} /></span>
          <span>stocklock<span className="brand-period">.</span></span>
        </a>
        <div className="workspace-switch">
          <span className="workspace-avatar">S</span>
          <span className="workspace-copy"><strong>Stockroom</strong><small>Inventory workspace</small></span>
          <ChevronDown size={15} />
        </div>
        <p className="nav-caption">WORKSPACE</p>
        <nav className="main-nav" aria-label="Main navigation">
          {navItems.map(({ id, label, icon: Icon }) => (
            <button key={id} className={`nav-item ${view === id ? 'active' : ''}`} onClick={() => setView(id)}>
              <Icon size={18} />
              <span>{label}</span>
              {id === 'reservations' && <span className="nav-dot" />}
            </button>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="help-card">
            <span className="help-icon"><Sparkles size={16} /></span>
            <strong>Stock, in sync.</strong>
            <p>Every reservation is backed by live inventory.</p>
          </div>
          <div className="profile-row">
            <span className="profile-avatar">{session.username.slice(0, 1).toUpperCase()}</span>
            <span className="profile-copy"><strong>{session.username}</strong><small>{admin ? 'Administrator' : 'Member'}</small></span>
            <button className="icon-button profile-logout" aria-label="Sign out" title="Sign out" onClick={signOut}>
              <LogOut size={17} />
            </button>
          </div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="breadcrumbs"><span>Workspace</span><span className="crumb-slash">/</span><strong>{navItems.find((item) => item.id === view)?.label}</strong></div>
          <div className="topbar-actions">
            <span className="connection-state"><span className="status-pulse" />Live inventory</span>
            <button className="icon-button topbar-avatar" aria-label="Account" onClick={signOut}>{session.username.slice(0, 1).toUpperCase()}</button>
          </div>
        </header>

        <div className="content-wrap">
          {view === 'catalog' && (
            <CatalogPage
              key={`catalog-${refreshKey}`}
              onNotify={notify}
              onChanged={() => setRefreshKey((value) => value + 1)}
            />
          )}
          {view === 'reservations' && (
            <ReservationsPage key={`reservations-${refreshKey}`} onNotify={notify} onChanged={() => setRefreshKey((value) => value + 1)} />
          )}
          {view === 'admin' && admin && (
            <AdminPage key={`admin-${refreshKey}`} onNotify={notify} onChanged={() => setRefreshKey((value) => value + 1)} />
          )}
        </div>
        <footer className="site-footer"><span>© {new Date().getFullYear()} StockLock</span><span><ShieldCheck size={14} /> Inventory protected by PostgreSQL</span></footer>
      </main>
      {toast && (
        <div className={`toast ${toast.tone}`} role="status">
          {toast.tone === 'success' ? <Check size={17} /> : <CircleAlert size={17} />}
          <span>{toast.text}</span>
          <button className="toast-close" aria-label="Dismiss notification" onClick={() => setToast(null)}><X size={15} /></button>
        </div>
      )}
    </div>
  )
}

function AuthScreen() {
  const { signIn, signUp } = useAuth()
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [visible, setVisible] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      if (mode === 'login') await signIn(username.trim(), password)
      else await signUp(username.trim(), email.trim(), password)
    } catch (reason) {
      setError(messageFrom(reason))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-visual">
        <a className="brand light-brand" href="#"><span className="brand-mark"><Command size={19} strokeWidth={2.5} /></span><span>stocklock<span className="brand-period">.</span></span></a>
        <div className="visual-orbit orbit-one" /><div className="visual-orbit orbit-two" />
        <div className="visual-content">
          <div className="visual-label"><span className="status-pulse" /> INVENTORY, IN MOTION</div>
          <h1>Make every<br />unit <em>count.</em></h1>
          <p>Know what is available. Reserve with confidence. Keep your operation moving.</p>
          <div className="visual-metric">
            <div className="metric-icon"><Boxes size={18} /></div>
            <div><strong>One source of truth</strong><span>Stock stays consistent, even at scale.</span></div>
            <ArrowUpRight size={17} className="metric-arrow" />
          </div>
          <div className="visual-dots"><span /><span /><span /><span /></div>
        </div>
        <div className="auth-visual-bottom"><span>BUILT FOR THE MOMENT IT MATTERS</span><span>01 — 03</span></div>
      </div>
      <div className="auth-panel">
        <div className="auth-panel-top"><span>Already part of the workspace?</span><button className="text-button" onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError('') }}>{mode === 'login' ? 'Create account' : 'Sign in'} <ArrowRight size={14} /></button></div>
        <div className="auth-form-wrap">
          <div className="auth-kicker"><span className="kicker-line" /> YOUR INVENTORY, AT A GLANCE</div>
          <h2>{mode === 'login' ? 'Welcome back.' : 'Get started.'}</h2>
          <p className="auth-subtitle">{mode === 'login' ? 'Sign in to pick up where you left off.' : 'Create your StockLock account in a few steps.'}</p>
          <form className="auth-form" onSubmit={submit}>
            {mode === 'register' && (
              <label className="field-label">Email address
                <input type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="you@company.com" required maxLength={255} />
              </label>
            )}
            <label className="field-label">Username
              <input autoComplete="username" value={username} onChange={(event) => setUsername(event.target.value)} placeholder="Your username" required maxLength={50} minLength={1} />
            </label>
            <label className="field-label">Password
              <span className="password-input"><input type={visible ? 'text' : 'password'} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} value={password} onChange={(event) => setPassword(event.target.value)} placeholder="Enter your password" required minLength={mode === 'register' ? 8 : 1} maxLength={72} /><button type="button" aria-label={visible ? 'Hide password' : 'Show password'} onClick={() => setVisible((value) => !value)}>{visible ? <EyeOff size={17} /> : <Eye size={17} />}</button></span>
              {mode === 'register' && <small className="field-hint">Use 8–72 characters.</small>}
            </label>
            {error && <div className="form-alert" role="alert"><CircleAlert size={16} />{error}</div>}
            <button className="primary-button auth-submit" type="submit" disabled={busy}>
              {busy ? <LoaderCircle size={17} className="spin" /> : <span>{mode === 'login' ? 'Sign in to workspace' : 'Create your account'}</span>}
              {!busy && <ArrowRight size={17} />}
            </button>
          </form>
          <div className="auth-divider"><span /> <small>SECURE ACCESS</small> <span /></div>
          <p className="auth-privacy"><ShieldCheck size={15} /> Your account is protected with encrypted authentication.</p>
          <div className="auth-switch"><span>{mode === 'login' ? 'New to StockLock?' : 'Already have an account?'}</span><button className="text-button" onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError('') }}>{mode === 'login' ? 'Create an account' : 'Sign in'}</button></div>
        </div>
        <span className="auth-copyright">© {new Date().getFullYear()} StockLock, Inc.</span>
      </div>
    </div>
  )
}

function CatalogPage({ onNotify, onChanged }: { onNotify: (text: string, tone?: 'success' | 'error') => void; onChanged: () => void }) {
  const [products, setProducts] = useState<Product[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [query, setQuery] = useState('')
  const [selected, setSelected] = useState<Product | null>(null)
  const searchInput = useRef<HTMLInputElement>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const result = await api.products(page, 12)
      setProducts(result.content)
      setTotalPages(result.totalPages)
    } catch (reason) {
      setError(messageFrom(reason))
    } finally {
      setLoading(false)
    }
  }, [page])

  useEffect(() => { void load() }, [load])

  useEffect(() => {
    function focusSearch(event: KeyboardEvent) {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        searchInput.current?.focus()
      }
    }
    window.addEventListener('keydown', focusSearch)
    return () => window.removeEventListener('keydown', focusSearch)
  }, [])

  const filtered = useMemo(() => products.filter((product) => {
    const needle = query.trim().toLowerCase()
    return !needle || [product.name, product.sku, product.description ?? ''].some((value) => value.toLowerCase().includes(needle))
  }), [products, query])

  return (
    <section className="page-section">
      <div className="page-heading">
        <div><div className="eyebrow"><span className="eyebrow-bar" /> CATALOGUE</div><h1>Find your next <em>move.</em></h1><p>Browse live stock and reserve the units you need.</p></div>
        <button className="quiet-button" onClick={() => void load()} disabled={loading}><RefreshCw size={15} className={loading ? 'spin' : ''} /> Refresh</button>
      </div>
      <div className="catalog-toolbar">
        <div className="search-field"><Search size={17} /><input ref={searchInput} value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search products or SKU…" aria-label="Search products on this page" /><kbd>Ctrl / ⌘ K</kbd></div>
        <div className="toolbar-note"><span className="status-pulse" /> Availability updates live</div>
      </div>
      <div className="section-rule"><span>AVAILABLE PRODUCTS</span><span>{loading ? 'Loading…' : `${products.length} shown`}</span></div>
      {error && <InlineError message={error} onRetry={() => void load()} />}
      {loading ? <ProductSkeleton /> : filtered.length ? (
        <div className="product-grid">
          {filtered.map((product, index) => <ProductCard key={product.id} product={product} index={index} onClick={() => setSelected(product)} />)}
        </div>
      ) : !error ? <EmptyState icon={<Package size={22} />} title={query ? 'No matches found' : 'Nothing in the catalogue yet'} text={query ? 'Try another product name or SKU.' : 'Products added by your team will show up here.'} /> : null}
      {!loading && totalPages > 1 && <Pagination page={page} totalPages={totalPages} onChange={setPage} />}
      {selected && <ProductDialog product={selected} onClose={() => setSelected(null)} onNotify={onNotify} onReserved={() => { onChanged(); void load() }} />}
    </section>
  )
}

function ProductCard({ product, index, onClick }: { product: Product; index: number; onClick: () => void }) {
  const palette = ['peach', 'blue', 'green', 'lavender']
  return (
    <button className="product-card" onClick={onClick} style={{ animationDelay: `${index * 45}ms` }}>
      <div className={`product-art ${palette[index % palette.length]}`}>
        {product.imageUrl ? <img src={product.imageUrl} alt="" onError={(event) => { event.currentTarget.style.display = 'none' }} /> : <Package size={34} strokeWidth={1.35} />}
        <span className="art-sku">{product.sku}</span>
        <span className="card-arrow"><ArrowUpRight size={16} /></span>
      </div>
      <div className="product-card-body">
        <div className="product-category"><span>PRODUCT</span><span className="stock-tag">View stock <ArrowRight size={12} /></span></div>
        <h3>{product.name}</h3>
        <p>{product.description || 'Thoughtfully stocked for your operation.'}</p>
        <div className="product-card-footer"><strong>{formatCurrency(product.price)}</strong><span>{product.active ? 'Active' : 'Inactive'} <span className={`active-dot ${product.active ? '' : 'muted'}`} /></span></div>
      </div>
    </button>
  )
}

function ProductDialog({ product, onClose, onNotify, onReserved }: { product: Product; onClose: () => void; onNotify: (text: string, tone?: 'success' | 'error') => void; onReserved: () => void }) {
  const { session } = useAuth()
  const [inventory, setInventory] = useState<Inventory | null>(null)
  const [loading, setLoading] = useState(true)
  const [quantity, setQuantity] = useState(1)
  const [busy, setBusy] = useState(false)
  const idempotencyKey = useRef(crypto.randomUUID())

  useEffect(() => {
    let active = true
    api.inventory(product.id).then((value) => { if (active) setInventory(value) }).catch((error) => { if (active) onNotify(messageFrom(error), 'error') }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [product.id, onNotify])

  useEffect(() => {
    function onKey(event: KeyboardEvent) { if (event.key === 'Escape') onClose() }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  async function reserve(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!inventory || quantity < 1 || quantity > inventory.availableQuantity) return
    setBusy(true)
    try {
      await api.createReservation(product.id, quantity, idempotencyKey.current)
      onNotify(`${quantity} ${quantity === 1 ? 'unit' : 'units'} reserved for ${product.name}.`)
      onReserved()
      onClose()
    } catch (error) {
      onNotify(messageFrom(error), 'error')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="dialog-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
      <section className="product-dialog" role="dialog" aria-modal="true" aria-labelledby="dialog-title">
        <button className="dialog-close icon-button" onClick={onClose} aria-label="Close product details"><X size={18} /></button>
        <div className="dialog-art"><div className="dialog-art-ring"><Package size={42} strokeWidth={1.3} /></div><span>STOCKLOCK / {product.sku}</span></div>
        <div className="dialog-content">
          <div className="eyebrow"><span className="eyebrow-bar" /> PRODUCT DETAILS</div>
          <h2 id="dialog-title">{product.name}</h2>
          <p className="dialog-description">{product.description || 'No description provided.'}</p>
          <div className="dialog-price">{formatCurrency(product.price)} <small>per unit</small></div>
          <div className="inventory-meter">
            <div className="meter-top"><span>AVAILABLE NOW</span><strong>{loading ? '—' : inventory?.availableQuantity ?? 0} <small>units</small></strong></div>
            <div className="meter-track"><span style={{ width: `${inventory ? Math.min(100, (inventory.availableQuantity / Math.max(inventory.totalQuantity, 1)) * 100) : 0}%` }} /></div>
            <div className="meter-legend"><span>Reserved {inventory?.reservedQuantity ?? '—'}</span><span>Total {inventory?.totalQuantity ?? '—'}</span></div>
          </div>
          {session && inventory && inventory.availableQuantity > 0 ? (
            <form className="reserve-form" onSubmit={reserve}>
              <label className="field-label" htmlFor="reserve-quantity">Quantity</label>
              <div className="reserve-controls"><div className="number-stepper"><button type="button" aria-label="Decrease quantity" onClick={() => setQuantity((value) => Math.max(1, value - 1))}>−</button><input id="reserve-quantity" type="number" min={1} max={inventory.availableQuantity} value={quantity} onChange={(event) => { setQuantity(Number(event.target.value)); idempotencyKey.current = crypto.randomUUID() }} required /><button type="button" aria-label="Increase quantity" onClick={() => { setQuantity((value) => Math.min(inventory.availableQuantity, value + 1)); idempotencyKey.current = crypto.randomUUID() }}>+</button></div>
                <button className="primary-button reserve-button" type="submit" disabled={busy || loading || quantity > inventory.availableQuantity}>{busy ? <LoaderCircle size={17} className="spin" /> : <>Reserve units <ArrowRight size={16} /></>}</button></div>
              <small className="form-footnote"><ShieldCheck size={13} /> Stock is held securely for 5 minutes.</small>
            </form>
          ) : <div className={`inventory-note ${inventory?.availableQuantity === 0 ? 'empty' : ''}`}>{loading ? <><LoaderCircle size={15} className="spin" /> Checking live inventory…</> : inventory?.availableQuantity === 0 ? 'Currently out of stock' : 'Sign in to reserve this product.'}</div>}
        </div>
      </section>
    </div>
  )
}

function ReservationsPage({ onNotify, onChanged }: { onNotify: (text: string, tone?: 'success' | 'error') => void; onChanged: () => void }) {
  const [items, setItems] = useState<Reservation[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [filter, setFilter] = useState<'ALL' | ReservationStatus>('ALL')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [working, setWorking] = useState<string | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const result = await api.reservations(page, 10)
      setItems(result.content)
      setTotalPages(result.totalPages)
    } catch (reason) {
      setError(messageFrom(reason))
    } finally {
      setLoading(false)
    }
  }, [page])

  useEffect(() => { void load() }, [load])

  async function transition(item: Reservation, action: 'confirm' | 'cancel') {
    setWorking(item.id)
    try {
      const updated = action === 'confirm' ? await api.confirmReservation(item.id) : await api.cancelReservation(item.id)
      onNotify(updated.status === 'EXPIRED' ? 'This reservation expired and the stock was released.' : action === 'confirm' ? 'Reservation confirmed.' : 'Reservation cancelled.')
      onChanged()
      await load()
    } catch (reason) {
      onNotify(messageFrom(reason), 'error')
    } finally {
      setWorking(null)
    }
  }

  const visible = filter === 'ALL' ? items : items.filter((item) => item.status === filter)

  return (
    <section className="page-section">
      <div className="page-heading">
        <div><div className="eyebrow"><span className="eyebrow-bar" /> RESERVATIONS</div><h1>Your stock, <em>secured.</em></h1><p>Track holds and manage your reservation lifecycle.</p></div>
        <button className="quiet-button" onClick={() => void load()} disabled={loading}><RefreshCw size={15} className={loading ? 'spin' : ''} /> Refresh</button>
      </div>
      <div className="reservation-summary">
        <div className="summary-icon"><TicketCheck size={20} /></div><div><span>ON THIS PAGE</span><strong>{items.length} <small>reservation{items.length === 1 ? '' : 's'}</small></strong></div><div className="summary-divider" /><div className="summary-stat"><span>Pending</span><strong>{items.filter((item) => item.status === 'PENDING').length}</strong></div><div className="summary-stat"><span>Confirmed</span><strong>{items.filter((item) => item.status === 'CONFIRMED').length}</strong></div>
      </div>
      <div className="table-toolbar"><div className="filter-title"><Filter size={15} /> Filter by status</div><div className="filter-pills">{(['ALL', 'PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED'] as const).map((value) => <button key={value} onClick={() => setFilter(value)} className={`filter-pill ${filter === value ? 'selected' : ''}`}>{value === 'ALL' ? 'All' : titleCase(value)}</button>)}</div></div>
      {error && <InlineError message={error} onRetry={() => void load()} />}
      <div className="reservation-list">
        {loading ? <div className="loading-row"><LoaderCircle className="spin" /> Loading reservations…</div> : visible.length ? visible.map((item) => <ReservationRow key={item.id} item={item} working={working === item.id} onTransition={transition} />) : !error ? <EmptyState icon={<TicketCheck size={22} />} title={filter === 'ALL' ? 'No reservations yet' : `No ${titleCase(filter.toLowerCase())} reservations`} text={filter === 'ALL' ? 'Reserve a product from the catalogue and it will appear here.' : 'Try another status filter.'} /> : null}
      </div>
      {!loading && totalPages > 1 && <Pagination page={page} totalPages={totalPages} onChange={setPage} />}
      <div className="reservation-footnote"><Clock3 size={15} /> Pending reservations hold inventory for a limited time. Expired holds automatically return to available stock.</div>
    </section>
  )
}

function ReservationRow({ item, working, onTransition }: { item: Reservation; working: boolean; onTransition: (item: Reservation, action: 'confirm' | 'cancel') => void }) {
  const pending = item.status === 'PENDING'
  const expired = new Date(item.expiresAt).getTime() <= Date.now()
  return (
    <article className="reservation-row">
      <div className="reservation-product-icon"><Package size={19} /></div>
      <div className="reservation-main"><div className="reservation-name">{item.productName}<span className="reservation-qty">× {item.quantity}</span></div><div className="reservation-meta"><span>{item.productSku}</span><span className="meta-separator">·</span><span>Placed {formatDate(item.createdAt)}</span><span className="meta-separator">·</span><span className="reservation-id">{item.id.slice(0, 8)}</span></div></div>
      <div className="reservation-expiry"><span>{pending ? expired ? 'Expired' : 'HOLD EXPIRES' : 'UPDATED'}</span><strong>{pending ? expired ? 'Action needed' : formatDate(item.expiresAt) : formatDate(item.updatedAt)}</strong></div>
      <StatusBadge status={item.status} />
      {pending && !expired && <div className="row-actions"><button className="row-action secondary" onClick={() => onTransition(item, 'cancel')} disabled={working}>Cancel</button><button className="row-action primary" onClick={() => onTransition(item, 'confirm')} disabled={working}>{working ? <LoaderCircle size={15} className="spin" /> : <><Check size={14} /> Confirm</>}</button></div>}
      {pending && expired && <div className="row-actions"><button className="row-action secondary" onClick={() => onTransition(item, 'confirm')} disabled={working}>{working ? <LoaderCircle size={15} className="spin" /> : 'Refresh status'}</button></div>}
    </article>
  )
}

function AdminPage({ onNotify, onChanged }: { onNotify: (text: string, tone?: 'success' | 'error') => void; onChanged: () => void }) {
  const [products, setProducts] = useState<Product[]>([])
  const [inventory, setInventory] = useState<Record<number, Inventory>>({})
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [formBusy, setFormBusy] = useState(false)
  const [savingStock, setSavingStock] = useState<number | null>(null)
  const [inventoryFailures, setInventoryFailures] = useState(0)
  const [stockEdits, setStockEdits] = useState<Record<number, string>>({})
  const [newProduct, setNewProduct] = useState({ sku: '', name: '', description: '', price: '', imageUrl: '' })
  const [query, setQuery] = useState('')
  const [editing, setEditing] = useState<Product | null>(null)
  const [editForm, setEditForm] = useState({ name: '', description: '', price: '', imageUrl: '' })
  const [editBusy, setEditBusy] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const result = await api.products(0, 100)
      setProducts(result.content)
      const entries = await Promise.all(result.content.map(async (product) => {
        try { return [product.id, await api.inventory(product.id)] as const } catch { return null }
      }))
      setInventoryFailures(entries.filter((entry) => entry === null).length)
      const next = Object.fromEntries(entries.filter((entry): entry is readonly [number, Inventory] => entry !== null))
      setInventory(next)
      setStockEdits(Object.fromEntries(Object.entries(next).map(([id, value]) => [id, String(value.totalQuantity)])))
    } catch (reason) {
      setError(messageFrom(reason))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { void load() }, [load])

  async function createProduct(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setFormBusy(true)
    try {
      await api.createProduct({ ...newProduct, price: Number(newProduct.price), active: true })
      setNewProduct({ sku: '', name: '', description: '', price: '', imageUrl: '' })
      onNotify('Product created. Set its starting stock below.')
      await load()
      onChanged()
    } catch (reason) {
      onNotify(messageFrom(reason), 'error')
    } finally {
      setFormBusy(false)
    }
  }

  async function saveStock(productId: number) {
    const value = Number(stockEdits[productId])
    if (!Number.isInteger(value) || value < 0) {
      onNotify('Enter a whole number of zero or more.', 'error')
      return
    }
    setSavingStock(productId)
    try {
      const updated = await api.adjustInventory(productId, value)
      setInventory((current) => ({ ...current, [productId]: updated }))
      onNotify(`Stock updated for ${updated.productName}.`)
      onChanged()
    } catch (reason) {
      onNotify(messageFrom(reason), 'error')
    } finally {
      setSavingStock(null)
    }
  }

  function startEditing(product: Product) {
    setEditing(product)
    setEditForm({
      name: product.name,
      description: product.description ?? '',
      price: String(product.price),
      imageUrl: product.imageUrl ?? '',
    })
  }

  async function updateProduct(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!editing) return
    setEditBusy(true)
    try {
      const updated = await api.updateProduct(editing.id, {
        name: editForm.name.trim(),
        description: editForm.description,
        price: Number(editForm.price),
        imageUrl: editForm.imageUrl,
      })
      setProducts((current) => current.map((product) => product.id === updated.id ? updated : product))
      setEditing(null)
      onNotify(`Product details updated for ${updated.name}.`)
      onChanged()
    } catch (reason) {
      onNotify(messageFrom(reason), 'error')
    } finally {
      setEditBusy(false)
    }
  }

  const visible = products.filter((product) => `${product.name} ${product.sku}`.toLowerCase().includes(query.toLowerCase()))
  const totals = Object.values(inventory).reduce((sum, item) => ({ available: sum.available + item.availableQuantity, reserved: sum.reserved + item.reservedQuantity }), { available: 0, reserved: 0 })

  return (
    <section className="page-section">
      <div className="page-heading">
        <div><div className="eyebrow"><span className="eyebrow-bar" /> ADMINISTRATION</div><h1>Stock, <em>in control.</em></h1><p>Keep the catalogue and live quantities in one place.</p></div>
        <button className="quiet-button" onClick={() => void load()} disabled={loading}><RefreshCw size={15} className={loading ? 'spin' : ''} /> Refresh</button>
      </div>
      <div className="admin-stats">
        <div className="admin-stat"><span className="stat-icon mint"><Package size={17} /></span><span className="stat-label">PRODUCTS</span><strong>{loading ? '—' : products.length}</strong><small>In the catalogue</small></div>
        <div className="admin-stat"><span className="stat-icon peach"><Boxes size={17} /></span><span className="stat-label">AVAILABLE UNITS</span><strong>{loading ? '—' : totals.available}</strong><small>Ready to reserve</small></div>
        <div className="admin-stat"><span className="stat-icon lavender"><TicketCheck size={17} /></span><span className="stat-label">ON HOLD</span><strong>{loading ? '—' : totals.reserved}</strong><small>Currently reserved</small></div>
      </div>
      {error && <InlineError message={error} onRetry={() => void load()} />}
      <div className="admin-grid">
        <section className="admin-panel create-panel">
          <div className="panel-heading"><div><span className="panel-index">01 / CATALOGUE</span><h2>Add a product</h2></div><span className="panel-heading-icon"><Plus size={18} /></span></div>
          <form className="admin-form" onSubmit={createProduct}>
            <label className="field-label">Product name<input value={newProduct.name} onChange={(e) => setNewProduct({ ...newProduct, name: e.target.value })} required maxLength={255} placeholder="e.g. Studio headphones" /></label>
            <div className="form-columns"><label className="field-label">SKU<input value={newProduct.sku} onChange={(e) => setNewProduct({ ...newProduct, sku: e.target.value })} required maxLength={50} placeholder="ST-100" /></label><label className="field-label">Price<input value={newProduct.price} onChange={(e) => setNewProduct({ ...newProduct, price: e.target.value })} type="number" min="0" step="0.01" required placeholder="0.00" /></label></div>
            <label className="field-label">Description <span className="optional-label">OPTIONAL</span><textarea rows={3} value={newProduct.description} onChange={(e) => setNewProduct({ ...newProduct, description: e.target.value })} placeholder="A short, useful description" /></label>
            <label className="field-label">Image URL <span className="optional-label">OPTIONAL</span><input type="url" maxLength={512} value={newProduct.imageUrl} onChange={(e) => setNewProduct({ ...newProduct, imageUrl: e.target.value })} placeholder="https://" /></label>
            <button className="primary-button create-submit" type="submit" disabled={formBusy}>{formBusy ? <LoaderCircle size={16} className="spin" /> : <><Plus size={16} /> Create product</>}</button>
          </form>
        </section>
        <section className="admin-panel inventory-panel">
          <div className="panel-heading"><div><span className="panel-index">02 / LIVE STOCK</span><h2>Inventory levels</h2></div><span className="inventory-live"><span className="status-pulse" /> LIVE</span></div>
          <div className="inventory-search"><Search size={15} /><input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Filter products…" aria-label="Filter inventory" /></div>
          {inventoryFailures > 0 && <div className="inventory-load-error" role="alert">{inventoryFailures} inventory record{inventoryFailures === 1 ? '' : 's'} could not be loaded. <button onClick={() => void load()}>Retry</button></div>}
          {loading ? <div className="loading-row"><LoaderCircle className="spin" /> Loading inventory…</div> : (
            <div className="inventory-table-wrap"><table className="inventory-table"><thead><tr><th>PRODUCT</th><th>AVAILABLE</th><th>RESERVED</th><th>TOTAL</th><th>EDIT</th><th /></tr></thead><tbody>
              {visible.map((product) => {
                const stock = inventory[product.id]
                return <tr key={product.id}><td><div className="table-product"><span className="table-product-icon"><Package size={15} /></span><span><strong>{product.name}</strong><small>{product.sku}</small></span></div></td><td><span className="available-value">{stock?.availableQuantity ?? '—'}</span></td><td>{stock?.reservedQuantity ?? '—'}</td><td><input className="stock-input" type="number" min="0" aria-label={`Total stock for ${product.name}`} value={stockEdits[product.id] ?? ''} onChange={(event) => setStockEdits((current) => ({ ...current, [product.id]: event.target.value }))} /></td><td><button className="save-stock" onClick={() => startEditing(product)} aria-label={`Edit ${product.name}`}><Pencil size={14} /></button></td><td><button className="save-stock" onClick={() => void saveStock(product.id)} disabled={savingStock === product.id || !stock}>{savingStock === product.id ? <LoaderCircle size={15} className="spin" /> : <Check size={15} />}<span>Save</span></button></td></tr>
              })}
            </tbody></table>
            {visible.length === 0 && <div className="table-empty">No products match this filter.</div>}</div>
          )}
          <p className="inventory-warning"><ShieldCheck size={14} /> Total stock cannot be lowered below units already reserved or sold.</p>
        </section>
      </div>
      {editing && (
        <div className="dialog-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget && !editBusy) setEditing(null) }}>
          <section className="edit-dialog" role="dialog" aria-modal="true" aria-labelledby="edit-product-title">
            <div className="panel-heading"><div><span className="panel-index">PRODUCT / {editing.sku}</span><h2 id="edit-product-title">Edit product</h2></div><button className="icon-button" aria-label="Close edit product" onClick={() => setEditing(null)} disabled={editBusy}><X size={17} /></button></div>
            <form className="admin-form" onSubmit={updateProduct}>
              <label className="field-label">Product name<input value={editForm.name} onChange={(event) => setEditForm((current) => ({ ...current, name: event.target.value }))} required maxLength={255} /></label>
              <label className="field-label">Price<input value={editForm.price} onChange={(event) => setEditForm((current) => ({ ...current, price: event.target.value }))} type="number" min="0" step="0.01" required /></label>
              <label className="field-label">Description<textarea rows={3} value={editForm.description} onChange={(event) => setEditForm((current) => ({ ...current, description: event.target.value }))} /></label>
              <label className="field-label">Image URL<input type="url" maxLength={512} value={editForm.imageUrl} onChange={(event) => setEditForm((current) => ({ ...current, imageUrl: event.target.value }))} placeholder="https://" /></label>
              <button className="primary-button create-submit" type="submit" disabled={editBusy}>{editBusy ? <LoaderCircle size={16} className="spin" /> : <><Check size={16} /> Save product</>}</button>
            </form>
          </section>
        </div>
      )}
    </section>
  )
}

function StatusBadge({ status }: { status: ReservationStatus }) {
  return <span className={`status-badge ${status.toLowerCase()}`}><span />{titleCase(status)}</span>
}

function titleCase(value: string) {
  return value.toLowerCase().replace(/^\w/, (letter) => letter.toUpperCase())
}

function Pagination({ page, totalPages, onChange }: { page: number; totalPages: number; onChange: (page: number) => void }) {
  return <div className="pagination"><span>Page <strong>{page + 1}</strong> of <strong>{totalPages}</strong></span><div><button className="icon-button" aria-label="Previous page" disabled={page === 0} onClick={() => onChange(page - 1)}><ChevronLeft size={17} /></button><button className="icon-button" aria-label="Next page" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}><ChevronRight size={17} /></button></div></div>
}

function ProductSkeleton() {
  return <div className="product-grid">{[1, 2, 3, 4].map((item) => <div className="skeleton-card" key={item}><div className="skeleton-art shimmer" /><div className="skeleton-line shimmer" /><div className="skeleton-line short shimmer" /></div>)}</div>
}

function InlineError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return <div className="inline-error" role="alert"><CircleAlert size={17} /><span>{message}</span><button onClick={onRetry}>Try again</button></div>
}

function EmptyState({ icon, title, text }: { icon: ReactNode; title: string; text: string }) {
  return <div className="empty-state"><span className="empty-icon">{icon}</span><h3>{title}</h3><p>{text}</p></div>
}

export default App
