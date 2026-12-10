import { createContext, useContext, useState } from 'react';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
    const [user, setUser] = useState(() => {
        const saved = localStorage.getItem('bidtrax_user');
        return saved ? JSON.parse(saved) : null;
    });

    const saveAuth = (authResponse) => {
        localStorage.setItem('bidtrax_token', authResponse.accessToken);
        const userData = {
            id: authResponse.userId,
            email: authResponse.email,
            displayName: authResponse.displayName,
        };
        localStorage.setItem('bidtrax_user', JSON.stringify(userData));
        setUser(userData);
    };

    const logout = () => {
        localStorage.removeItem('bidtrax_token');
        localStorage.removeItem('bidtrax_user');
        setUser(null);
    };

    return (
        <AuthContext.Provider value={{ user, saveAuth, logout }}>
            {children}
        </AuthContext.Provider>
    );
}

export const useAuth = () => useContext(AuthContext);