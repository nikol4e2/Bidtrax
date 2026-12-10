import { useEffect, useState } from 'react';

export function useCountdown(endsAtIso) {
    const [remaining, setRemaining] = useState('');
    const [isExpired, setIsExpired] = useState(false);

    useEffect(() => {
        if (!endsAtIso) return;
        const target = new Date(endsAtIso).getTime();

        const update = () => {
            const diff = target - Date.now();
            if (diff <= 0) {
                setRemaining('Ended');
                setIsExpired(true);
                return;
            }
            const hours = Math.floor(diff / 3_600_000);
            const minutes = Math.floor((diff % 3_600_000) / 60_000);
            const seconds = Math.floor((diff % 60_000) / 1000);
            setRemaining(`${hours}h ${minutes}m ${seconds}s`);
            setIsExpired(false);
        };

        update();
        const timer = setInterval(update, 1000);
        return () => clearInterval(timer);
    }, [endsAtIso]);

    return { remaining, isExpired };
}