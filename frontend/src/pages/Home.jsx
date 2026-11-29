import { useEffect, useState } from 'react'
import { getHealth } from '../services/api.js'



function Home() {

    const [status, setStatus] = useState("Vérification en cours...");

    useEffect(() => {
        let ignore = false;
        getHealth()
            .then((data) => {
                if (!ignore) {
                    setStatus(data.status);
                }
            })
            .catch(() => {
                if (!ignore) {
                    setStatus("Le back ne répond pas");
                }
            });

        return () => {
            ignore = true;
        };
    }, []);

    return (
        <div>
            <h1>iSport</h1>

            <p>Statut du back : {status}</p>
        </div>
    );
}

export default Home;

