FROM nginx:1.27-alpine
COPY . /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
# Inside Docker the web page calls the API on its own address; nginx forwards it to the gateway
RUN rm /usr/share/nginx/html/Dockerfile /usr/share/nginx/html/nginx.conf \
 && sed -i "s|const API_BASE = 'http://localhost:8080';|const API_BASE = '';|" /usr/share/nginx/html/js/api.js
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=5s --retries=5 CMD wget -qO- http://127.0.0.1/ || exit 1
