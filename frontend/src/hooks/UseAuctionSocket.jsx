import { useEffect, useRef } from 'react';
import { Client } from '@stomp/stompjs';

const rawWsUrl = import.meta.env.VITE_WS_URL ?? '/ws';
const WS_URL = rawWsUrl.startsWith('/')
    ? `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}${rawWsUrl}`
    : rawWsUrl;

export function useAuctionSocket(auctionId, onEvent) {
    const callbackRef = useRef(onEvent);
    callbackRef.current = onEvent;

    useEffect(() => {
        if (!auctionId) return;

        const client = new Client({
            brokerURL: WS_URL,
            reconnectDelay: 3000,
            onConnect: () => {
                client.subscribe(`/topic/auctions/${auctionId}`, (message) => {
                    const event = JSON.parse(message.body);
                    callbackRef.current(event);
                });
            },
        });

        client.activate();

        return () => {
            client.deactivate();
        };
    }, [auctionId]);
}