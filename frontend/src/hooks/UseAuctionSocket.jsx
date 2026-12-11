import { useEffect, useRef } from 'react';
import { Client } from '@stomp/stompjs';

const WS_URL = import.meta.env.VITE_WS_URL?.startsWith('/')
    ? `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}${import.meta.env.VITE_WS_URL}`
    : (import.meta.env.VITE_WS_URL ?? 'ws://localhost:8080/ws');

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