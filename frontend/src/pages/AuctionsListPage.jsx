import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Clock, Gavel } from 'lucide-react';
import { api } from '../api/client';
import { useCountdown } from '../hooks/useCountdown.jsx';

function AuctionCard({ auction }) {
    const { remaining, isExpired } = useCountdown(auction.endsAt);

    return (
        <Link to={`/auctions/${auction.id}`} className="card auction-card">
            <div className="card-header">
        <span className={`badge ${auction.status === 'ACTIVE' && !isExpired ? 'active' : 'ended'}`}>
          {auction.status === 'ACTIVE' && !isExpired ? 'ACTIVE' : 'ENDED'}
        </span>
                <span className="timer">
          <Clock size={14} /> {remaining}
        </span>
            </div>

            <h3>{auction.title}</h3>
            <p className="muted line-clamp">{auction.description}</p>

            <div className="card-footer">
                <div>
                    <span className="label">Current Price</span>
                    <div className="price">${Number(auction.currentPrice).toFixed(2)}</div>
                </div>
                <span className="seller">by {auction.sellerDisplayName}</span>
            </div>
        </Link>
    );
}

export default function AuctionsListPage() {
    const [auctions, setAuctions] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');

    useEffect(() => {
        api.getAuctions()
            .then((page) => setAuctions(page.content || []))
            .catch((err) => setError(err.message))
            .finally(() => setLoading(false));
    }, []);

    if (loading) return <p className="muted">Loading auctions...</p>;
    if (error) return <div className="alert error">{error}</div>;

    return (
        <div>
            <div className="page-header">
                <h1><Gavel size={24} /> Live Auctions</h1>
            </div>

            {auctions.length === 0 ? (
                <div className="card">No auctions yet. Create the first one!</div>
            ) : (
                <div className="grid">
                    {auctions.map((auction) => (
                        <AuctionCard key={auction.id} auction={auction} />
                    ))}
                </div>
            )}
        </div>
    );
}