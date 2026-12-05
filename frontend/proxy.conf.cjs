module.exports = {
  '/api/**': { target: process.env.CRM_API_TARGET || 'http://localhost:8080', changeOrigin: true }
};
