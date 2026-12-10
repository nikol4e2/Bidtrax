import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';

export default function CreateAuctionPage() {
    const [title, setTitle] = useState('');
    const [description, setDescription] = useState('');
    const [startingPrice, setStartingPrice] = useState('50.00');
    const [durationMinutes, setDurationMinutes] = useState('60');
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(false);

    const navigate = useNavigate();

    const handleSubmit = async (e) => {
        e.preventDefault();
        setError('');
        setLoading(true);
        try {
            const endsAt = new Date(Date.now() + Number(durationMinutes) * 60_000).toISOString();
            const created = await api.createAuction({
                title,
                description,
                startingPrice: Number(startingPrice),
                endsAt,
            });
            navigate(`/auctions/${created.id}`);
        } catch (err) {
            setError(err.message);
        } finally {
            setLoading(false);
        }
    };

    return (
        <div className="card auth-card">
            <h2>Create New Auction</h2>
            {error && <div className="alert error">{error}</div>}

            <form onSubmit={handleSubmit} className="form">
                <label>
                    Title
                    <input
                        type="text"
                        required
                        maxLength={120}
                        value={title}
                        onChange={(e) => setTitle(e.target.value)}
                        placeholder="Mechanical Keyboard"
                    />
                </label>

                <label>
                    Description
                    <textarea
                        rows={3}
                        required
                        value={description}
                        onChange={(e) => setDescription(e.target.value)}
                        placeholder="Condition, specs, included accessories..."
                    />
                </label>

                <label>
                    Starting Price ($)
                    <input
                        type="number"
                        step="0.01"
                        min="0.01"
                        required
                        value={startingPrice}
                        onChange={(e) => setStartingPrice(e.target.value)}
                    />
                </label>

                <label>
                    Duration
                    <select
                        value={durationMinutes}
                        onChange={(e) => setDurationMinutes(e.target.value)}
                    >
                        <option value="2">2 minutes (quick live test)</option>
                        <option value="15">15 minutes</option>
                        <option value="60">1 hour</option>
                        <option value="1440">24 hours</option>
                    </select>
                </label>

                <button type="submit" className="btn primary" disabled={loading}>
                    {loading ? 'Creating...' : 'Publish Auction'}
                </button>
            </form>
        </div>
    );
}