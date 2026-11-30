# ==========================================
# Build Stage
# ==========================================
FROM node:20-alpine AS builder

WORKDIR /app

# Copy dependency specifications
COPY package.json package-lock.json ./

# Clean install reproducible dependencies
RUN npm ci

# Copy application source files
COPY . .

# Compile production bundle
RUN npm run build

# ==========================================
# Production Web Server Stage (Nginx)
# ==========================================
FROM nginx:alpine

# Copy compiled static assets
COPY --from=builder /app/dist /usr/share/nginx/html

# Copy custom Nginx reverse proxy and SPA configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
