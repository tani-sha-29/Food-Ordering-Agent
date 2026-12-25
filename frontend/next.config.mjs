const api = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8081";
// The browser calls /backend/*, so the Spring app needs no CORS setup.
export default { rewrites: async () => [{ source: "/backend/:path*", destination: `${api}/api/:path*` }] };
