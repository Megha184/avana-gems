import { useEffect } from 'react'
import { BrowserRouter, Route, Routes, useLocation } from 'react-router-dom'
import { trackPageView } from './api/analytics'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { CartProvider } from './cart/CartContext'
import { StoreHeader } from './components/StoreHeader'
import { ScrollToTop } from './components/ScrollToTop'
import { Footer } from './components/Footer'
import { HomePage } from './pages/HomePage'
import { PhilosophyPage } from './pages/PhilosophyPage'
import { PolicyPage } from './pages/PolicyPage'
import { StoneGuidePage } from './pages/StoneGuidePage'
import { FounderJourneyPage } from './pages/FounderJourneyPage'
import { JournalListPage } from './pages/JournalListPage'
import { JournalPostPage } from './pages/JournalPostPage'
import { QuizPage } from './pages/QuizPage'
import { ListingPage } from './pages/ListingPage'
import { ProductPage } from './pages/ProductPage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import { CartPage } from './pages/CartPage'
import { CheckoutPage } from './pages/CheckoutPage'
import { OrdersPage } from './pages/OrdersPage'
import { OrderDetailPage } from './pages/OrderDetailPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { AdminRoute } from './admin/AdminRoute'
import { AdminLayout } from './admin/AdminLayout'
import { ProductsAdmin } from './admin/pages/ProductsAdmin'
import { InventoryAdmin } from './admin/pages/InventoryAdmin'
import { OrdersAdmin } from './admin/pages/OrdersAdmin'
import { OrderDetailAdmin } from './admin/pages/OrderDetailAdmin'
import { CouponsAdmin } from './admin/pages/CouponsAdmin'
import { BlogAdmin } from './admin/pages/BlogAdmin'
import { QuizAdmin } from './admin/pages/QuizAdmin'
import { ReviewsModeration } from './admin/pages/ReviewsModeration'
import { ContentBlocksEditor } from './admin/pages/ContentBlocksEditor'
import { ReportsDashboard } from './admin/pages/ReportsDashboard'
import './components/catalog.css'

function PageViewTracker() {
  const { pathname } = useLocation()
  useEffect(() => {
    trackPageView(pathname)
  }, [pathname])
  return null
}

export default function App() {
  return (
    <AuthProvider>
      <CartProvider>
        <BrowserRouter>
          <ScrollToTop />
          <PageViewTracker />
          <StoreHeader />
          <main className="store-main pt-24">
            <Routes>
              <Route path="/" element={<HomePage />} />
              <Route path="/philosophy" element={<PhilosophyPage />} />
              <Route path="/shipping-returns" element={<PolicyPage policy="shipping-returns" />} />
              <Route path="/privacy" element={<PolicyPage policy="privacy" />} />
              <Route path="/terms" element={<PolicyPage policy="terms" />} />
              <Route path="/contact" element={<PolicyPage policy="contact" />} />
              <Route path="/stones/:slug" element={<StoneGuidePage />} />
              <Route path="/journey" element={<FounderJourneyPage />} />
              <Route path="/journal" element={<JournalListPage />} />
              <Route path="/journal/:slug" element={<JournalPostPage />} />
              <Route path="/quiz" element={<QuizPage />} />
              <Route path="/shop" element={<ListingPage />} />
              <Route path="/collections/:slug" element={<ListingPage />} />
              <Route path="/products/:slug" element={<ProductPage />} />
              <Route path="/login" element={<LoginPage />} />
              <Route path="/register" element={<RegisterPage />} />
              <Route path="/cart" element={<CartPage />} />
              <Route
                path="/checkout"
                element={
                  <ProtectedRoute>
                    <CheckoutPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/orders"
                element={
                  <ProtectedRoute>
                    <OrdersPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/orders/:id"
                element={
                  <ProtectedRoute>
                    <OrderDetailPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/admin"
                element={
                  <AdminRoute>
                    <AdminLayout />
                  </AdminRoute>
                }
              >
                <Route index element={<ReportsDashboard />} />
                <Route path="products" element={<ProductsAdmin />} />
                <Route path="inventory" element={<InventoryAdmin />} />
                <Route path="orders" element={<OrdersAdmin />} />
                <Route path="orders/:id" element={<OrderDetailAdmin />} />
                <Route path="coupons" element={<CouponsAdmin />} />
                <Route path="blog" element={<BlogAdmin />} />
                <Route path="quiz" element={<QuizAdmin />} />
                <Route path="reviews" element={<ReviewsModeration />} />
                <Route path="content" element={<ContentBlocksEditor />} />
                <Route path="reports" element={<ReportsDashboard />} />
              </Route>
              <Route path="*" element={<NotFoundPage />} />
            </Routes>
          </main>
          <Footer />
        </BrowserRouter>
      </CartProvider>
    </AuthProvider>
  )
}
