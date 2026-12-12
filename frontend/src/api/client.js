const API_BASE = import.meta.env.VITE_API_URL ?? '/api/v1';

async function request(path,options={})
{
    const token = localStorage.getItem('bidtrax_token');
    const headers = {
        'Content-Type': 'application/json',
        ...(options.headers || {}),
    };

    if(token){
        headers.Authorization = `Bearer ${token}`;
    }

    const res=await fetch(`${API_BASE}${path}`, {...options,headers});


    if (!res.ok) {
        const errBody = await res.json().catch(() => null);
        throw new Error(errBody?.message || `Request failed (${res.status}) on ${API_BASE}${path}`);
    }
    return res.json();


}

export const api={
    login: (email, password) =>request("/auth/login",{
        method:"POST",
        body:JSON.stringify({email, password}),
    }),

    register: (email, displayName, password) =>
        request('/auth/register', {
            method: 'POST',
            body: JSON.stringify({ email, displayName, password }),
        }),
    getAuctions: (page = 0, size = 12) =>
        request(`/auctions?page=${page}&size=${size}`),

    getAuction: (id) =>
        request(`/auctions/${id}`),

    createAuction: (data) =>
        request('/auctions', {
            method: 'POST',
            body: JSON.stringify(data),
        }),

    getBids: (auctionId) =>
        request(`/auctions/${auctionId}/bids`),

    placeBid: (auctionId, amount) =>
        request(`/auctions/${auctionId}/bids`, {
            method: 'POST',
            body: JSON.stringify({ amount }),
        }),



}