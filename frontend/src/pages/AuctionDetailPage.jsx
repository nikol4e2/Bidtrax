import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { Clock, Radio, Trophy } from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useAuctionSocket } from '../hooks/UseAuctionSocket.jsx';
import { useCountdown } from '../hooks/useCountdown.jsx';

export default function AuctionDetailPage() {
    const { id } = useParams();
    const { user } = useAuth();

    const [auction, setAuction] = useState(null);
    const [bids, setBids] = useState([]);
    const [amount, setAmount] = useState('');
    const [error, setError] = useState('');
    const [submitting, setSubmitting] = useState(false);

    const { remaining, isExpired } = useCountdown(auction?.endsAt);

    useEffect(() => {
        Promise.all([api.getAuction(id), api.getBids(id)])
            .then(([auctionData, bidsData]) => {
                setAuction(auctionData);
                setBids(bidsData);
                setAmount((Number(auctionData.currentPrice) + 5).toFixed(2));
            })
            .catch((err) => setError(err.message));
    }, [id]);

    useAuctionSocket(auction?.id, (event) => {
        setAuction((prev) =>
            prev
                ? {
                    ...prev,
                    status: event.status,
                    currentPrice: event.currentPrice,
                    winnerId: event.winnerId,
                    winnerDisplayName: event.winnerId ? event.highestBidderName : prev.winnerDisplayName,
                }
                : prev
        );

        if (event.eventType === 'BID_PLACED') {
            setAmount((Number(event.currentPrice) + 5).toFixed(2));
            setBids((prev) => [
                {
                    id: `${event.occurredAt}-${event.currentPrice}`,
                    amount: event.currentPrice,
                    bidderId: event.highestBidderId,
                    bidderDisplayName: event.highestBidderName,
                    createdAt: event.occurredAt,
                },
                ...prev,
            ]);
        }
    });

    const handlePlaceBid = async (e) => {
        e.preventDefault();
        setError('');
        setSubmitting(true);
        try {
            await api.placeBid(id, Number(amount));
        } catch (err) {
            setError(err.message);
        } finally {
            setSubmitting(false);
        }
    };

    if (!auction) return error ? <div className="alert error">{error}</div> : <p>Loading...</p>;

    const isClosed = auction.status === 'ENDED' || isExpired;
    const isSeller = user && user.id === auction.sellerId;

    return (
        <div className="detail-layout">
            <div className="card">
                <div className="card-header">
          <span className={`badge ${!isClosed ? 'active' : 'ended'}`}>
            {!isClosed ? 'ACTIVE' : 'ENDED'}
          </span>
                    <span className="live-pill">
            <Radio size={14} /> Live STOMP
          </span>
                </div>

                <h1>{auction.title}</h1>
                <p className="description">{auction.description}</p>

                <div className="stats-row">
                    <div>
                        <span className="label">Current Price</span>
                        <div className="price-lg">${Number(auction.currentPrice).toFixed(2)}</div>
                    </div>
                    <div>
                        <span className="label">Time Remaining</span>
                        <div className="timer-lg"><Clock size={18} /> {remaining}</div>
                    </div>
                </div>

                <p className="muted">
                    Seller: <strong>{auction.sellerDisplayName}</strong> • Starting price: $
                    {Number(auction.startingPrice).toFixed(2)}
                </p>

                {auction.status === 'ENDED' && (
                    <div className="alert success">
                        <Trophy size={16} />{' '}
                        {auction.winnerDisplayName
                            ? `Winner: ${auction.winnerDisplayName} ($${Number(auction.currentPrice).toFixed(2)})`
                            : 'Auction ended with no bids.'}
                    </div>
                )}

                {error && <div className="alert error">{error}</div>}

                {!isClosed && (
                    <div className="bid-box">
                        {!user ? (
                            <p>
                                <Link to="/auth">Sign in</Link> to place a bid.
                            </p>
                        ) : isSeller ? (
                            <p className="muted">You cannot bid on your own auction.</p>
                        ) : (
                            <form onSubmit={handlePlaceBid} className="bid-form">
                                <input
                                    type="number"
                                    step="0.01"
                                    min={(Number(auction.currentPrice) + 0.01).toFixed(2)}
                                    required
                                    value={amount}
                                    onChange={(e) => setAmount(e.target.value)}
                                />
                                <button type="submit" className="btn primary" disabled={submitting}>
                                    {submitting ? 'Placing...' : 'Place Bid'}
                                </button>
                            </form>
                        )}
                    </div>
                )}
            </div>

            <div className="card">
                <h3>Bid History ({bids.length})</h3>
                {bids.length === 0 ? (
                    <p className="muted">No bids placed yet.</p>
                ) : (
                    <ul className="bid-list">
                        {bids.map((b) => (
                            <li key={b.id} className="bid-item">
                <span>
                  <strong>{b.bidderDisplayName}</strong>
                  <small className="muted">
                    {' '}
                      • {new Date(b.createdAt).toLocaleTimeString()}
                  </small>
                </span>
                                <span className="bid-amount">${Number(b.amount).toFixed(2)}</span>
                            </li>
                        ))}
                    </ul>
                )}
            </div>
        </div>
    );
}