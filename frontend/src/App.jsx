import { BrowserRouter, Routes, Route, Link, Navigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import AuctionsListPage from './pages/AuctionsListPage.jsx';
import AuctionDetailPage from './pages/AuctionDetailPage.jsx';
import CreateAuctionPage from './pages/CreateAuctionPage.jsx';
import AuthPage from './pages/AuthPage.jsx';

function Navbar() {
  const { user, logout } = useAuth();

  return (
      <header className="navbar">
        <div className="container nav-inner">
          <Link to="/" className="brand">Bidtrax</Link>
          <nav className="nav-links">
            <Link to="/">Auctions</Link>
            {user ? (
                <>
                  <Link to="/create" className="btn primary sm">+ New Auction</Link>
                  <span className="user-pill">{user.displayName}</span>
                  <button onClick={logout} className="btn ghost sm">Logout</button>
                </>
            ) : (
                <Link to="/auth" className="btn primary sm">Sign In</Link>
            )}
          </nav>
        </div>
      </header>
  );
}

function ProtectedRoute({ children }) {
  const { user } = useAuth();
  return user ? children : <Navigate to="/auth" replace />;
}

export default function App() {
  return (
      <AuthProvider>
        <BrowserRouter>
          <Navbar />
          <main className="container main-content">
            <Routes>
              <Route path="/" element={<AuctionsListPage />} />
              <Route path="/auctions/:id" element={<AuctionDetailPage />} />
              <Route
                  path="/create"
                  element={
                    <ProtectedRoute>
                      <CreateAuctionPage />
                    </ProtectedRoute>
                  }
              />
              <Route path="/auth" element={<AuthPage />} />
            </Routes>
          </main>
        </BrowserRouter>
      </AuthProvider>
  );
}